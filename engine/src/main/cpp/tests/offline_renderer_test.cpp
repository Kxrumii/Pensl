// Tes renderer offline dan penulis WAV float, termasuk gerbang paritas dengan jalur real-time.
#include <sys/resource.h>
#include <unistd.h>

#include <atomic>
#include <chrono>
#include <csignal>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <memory>
#include <string>
#include <thread>
#include <vector>

#include "core/constants.h"
#include "core/denormal.h"
#include "engine/engine_core.h"
#include "graph/graph_desc.h"
#include "graph/node_registry.h"
#include "offline/offline_renderer.h"
#include "offline/wav_float_sink.h"
#include "test_harness.h"

using namespace engine;

namespace {

constexpr int kLookahead240 = 9101;

// Node uji: menunda 240 frame dan melaporkannya sebagai latensi.
class LookaheadNode : public Node {
public:
    LookaheadNode() : l_(240, 0.0f), r_(240, 0.0f) {}
    int paramCount() const override { return 0; }
    void setParam(int, float) override {}
    void prepare() override {}
    void reset() override {
        std::fill(l_.begin(), l_.end(), 0.0f);
        std::fill(r_.begin(), r_.end(), 0.0f);
        pos_ = 0;
    }
    int latencyFrames() const override { return 240; }
    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float il = in[0].l[i], ir = in[0].r[i];
            out.l[i] = l_[pos_];
            out.r[i] = r_[pos_];
            l_[pos_] = il;
            r_[pos_] = ir;
            pos_ = (pos_ + 1) % 240;
        }
    }

private:
    std::vector<float> l_, r_;
    int pos_ = 0;
};

void ensureTestNodes() {
    static bool done = false;
    if (done) return;
    done = true;
    NodeInfo info;
    info.paramCount = 0;
    info.maxInputs = 1;
    registerNodeType(kLookahead240, info, [] { return std::make_unique<LookaheadNode>(); });
}

NodeDesc mk(int id, int type, std::vector<float> params = {}) {
    NodeDesc n;
    n.id = id;
    n.type = type;
    n.params = params;
    // Parameter yang tidak disebut memakai bawaan (nilainya netral), mis. parameter delay yang ditambahkan di Tahap 3.
    if (const NodeInfo* info = nodeInfo(type))
        for (size_t i = n.params.size(); i < info->defaults.size(); ++i) n.params.push_back(info->defaults[i]);
    return n;
}

GraphDesc gainGraph(float db) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain, {db}), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    return d;
}

GraphDesc delayGraph(float ms, float fb, float mix) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kDelay, {ms, fb, mix}), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    return d;
}

struct Pcm {
    std::vector<float> l, r;
};

Pcm randomPcm(int64_t n, uint32_t seed = 777) {
    Pcm p;
    p.l.resize(static_cast<size_t>(n));
    p.r.resize(static_cast<size_t>(n));
    uint32_t s = seed;
    auto next = [&] {
        s = s * 1664525u + 1013904223u;
        return (static_cast<float>(s >> 8) / 8388608.0f) - 1.0f;
    };
    for (int64_t i = 0; i < n; ++i) {
        p.l[i] = next();
        p.r[i] = next();
    }
    return p;
}

std::unique_ptr<AudioSource> memSource(const Pcm& p) { return std::make_unique<MemorySource>(p.l, p.r); }

std::string tmpPath(const char* name) {
    return (std::filesystem::temp_directory_path() /
            (std::string("engine_off_") + std::to_string(::getpid()) + "_" + name + ".wav"))
        .string();
}

bool exists(const std::string& p) { return std::filesystem::exists(p); }

struct WavInfo {
    bool ok = false;
    uint16_t format = 0, channels = 0, bits = 0, blockAlign = 0;
    uint32_t rate = 0, byteRate = 0, riffSize = 0, dataSize = 0;
    int64_t fileSize = 0;
    Pcm pcm;
};

WavInfo readWav(const std::string& path) {
    WavInfo w;
    std::FILE* f = std::fopen(path.c_str(), "rb");
    if (!f) return w;
    unsigned char h[44];
    if (std::fread(h, 1, 44, f) != 44) {
        std::fclose(f);
        return w;
    }
    auto u16 = [&](int o) { uint16_t v; std::memcpy(&v, h + o, 2); return v; };
    auto u32 = [&](int o) { uint32_t v; std::memcpy(&v, h + o, 4); return v; };
    const bool tags = std::memcmp(h, "RIFF", 4) == 0 && std::memcmp(h + 8, "WAVE", 4) == 0 &&
                      std::memcmp(h + 12, "fmt ", 4) == 0 && u32(16) == 16 && std::memcmp(h + 36, "data", 4) == 0;
    w.riffSize = u32(4);
    w.format = u16(20);
    w.channels = u16(22);
    w.rate = u32(24);
    w.byteRate = u32(28);
    w.blockAlign = u16(32);
    w.bits = u16(34);
    w.dataSize = u32(40);
    std::fseek(f, 0, SEEK_END);
    w.fileSize = std::ftell(f);
    std::fseek(f, 44, SEEK_SET);
    const size_t frames = w.dataSize / 8;
    std::vector<float> inter(frames * 2);
    const bool read = frames == 0 || std::fread(inter.data(), sizeof(float), inter.size(), f) == inter.size();
    std::fclose(f);
    w.pcm.l.resize(frames);
    w.pcm.r.resize(frames);
    for (size_t i = 0; i < frames; ++i) {
        w.pcm.l[i] = inter[2 * i];
        w.pcm.r[i] = inter[2 * i + 1];
    }
    w.ok = tags && read;
    return w;
}

// Sink uji yang meneruskan ke sink lain sambil memperlambat atau merekam progres.
class ProbeSink : public FrameSink {
public:
    ProbeSink(FrameSink& inner, std::atomic<float>* progress, int sleepMicros = 0)
        : inner_(inner), progress_(progress), sleepMicros_(sleepMicros) {}
    bool write(const float* l, const float* r, int frames) override {
        if (progress_) seen.push_back(progress_->load());
        if (sleepMicros_ > 0) std::this_thread::sleep_for(std::chrono::microseconds(sleepMicros_));
        return inner_.write(l, r, frames);
    }
    bool finish() override { return inner_.finish(); }
    void abort() override { inner_.abort(); }
    std::vector<float> seen;

private:
    FrameSink& inner_;
    std::atomic<float>* progress_;
    int sleepMicros_;
};

}  // namespace

TEST(gain_graph_output_equals_scaled_input) {
    const std::string path = tmpPath("gain");
    const Pcm in = randomPcm(200000);
    WavFloatSink sink(path);
    const RenderResult r = renderOffline(gainGraph(-6.0206f), memSource(in), sink, {}, nullptr, nullptr);
    CHECK(r.status == RenderResult::Status::Ok);
    CHECK_EQ(r.framesWritten, 200000);
    const WavInfo w = readWav(path);
    CHECK(w.ok);
    CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), 200000);
    double worst = 0.0;
    for (size_t i = 0; i < w.pcm.l.size() && i < in.l.size(); ++i) {
        worst = std::max(worst, std::fabs(static_cast<double>(w.pcm.l[i]) - 0.5 * in.l[i]));
        worst = std::max(worst, std::fabs(static_cast<double>(w.pcm.r[i]) - 0.5 * in.r[i]));
    }
    CHECK(worst < 1e-4);
    std::remove(path.c_str());
}

TEST(delay_tail_is_flushed_and_length_exact) {
    const std::string path = tmpPath("delay");
    const Pcm in = randomPcm(20000);
    WavFloatSink sink(path);
    const RenderResult r = renderOffline(delayGraph(10.0f, 0.5f, 0.3f), memSource(in), sink, {}, nullptr, nullptr);
    CHECK(r.status == RenderResult::Status::Ok);
    CHECK_EQ(r.framesWritten, 20000 + 7680);
    const WavInfo w = readWav(path);
    CHECK(w.ok);
    CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), 20000 + 7680);
    float tailMax = 0.0f;
    for (size_t i = w.pcm.l.size() - 256; i < w.pcm.l.size(); ++i)
        tailMax = std::max(tailMax, std::max(std::fabs(w.pcm.l[i]), std::fabs(w.pcm.r[i])));
    CHECK(tailMax < 3.1623e-5f);  // 10^(-4.5)
    std::remove(path.c_str());
}

TEST(latency_is_removed_from_output) {
    ensureTestNodes();
    const std::string path = tmpPath("latency");
    Pcm in;
    in.l.assign(1000, 0.0f);
    in.r.assign(1000, 0.0f);
    in.l[100] = in.r[100] = 1.0f;
    GraphDesc g;
    // Cabang Lookahead(240) dan cabang langsung bertemu di Mix; cabang langsung dikompensasi 240 frame.
    g.nodes = {mk(0, kSource), mk(1, kLookahead240), mk(2, kMix), mk(3, kOutput)};
    g.edges = {{0, 1, 0}, {1, 2, 0}, {0, 2, 1}, {2, 3, 0}};
    WavFloatSink sink(path);
    const RenderResult r = renderOffline(g, memSource(in), sink, {}, nullptr, nullptr);
    CHECK(r.status == RenderResult::Status::Ok);
    CHECK_EQ(r.framesWritten, 1000);
    const WavInfo w = readWav(path);
    CHECK(w.ok);
    CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), 1000);
    if (w.pcm.l.size() == 1000) {
        CHECK_NEAR(w.pcm.l[100], 2.0, 1e-6);
        CHECK_NEAR(w.pcm.r[100], 2.0, 1e-6);
        double others = 0.0;
        for (size_t i = 0; i < 1000; ++i)
            if (i != 100) others = std::max(others, static_cast<double>(std::fabs(w.pcm.l[i])));
        CHECK(others < 1e-6);
    }
    std::remove(path.c_str());
}

// Gerbang paritas: jalur real-time (ukuran blok acak) dan offline harus identik bit, termasuk ekor yang
// meluruh sampai daerah denormal. Keduanya berjalan di thread berbeda, masing-masing dengan FTZ.
TEST(realtime_path_equals_offline) {
    const int64_t n = 20000;
    Pcm in;
    in.l.assign(static_cast<size_t>(n), 0.0f);
    in.r.assign(static_cast<size_t>(n), 0.0f);
    const Pcm burst = randomPcm(200, 4242);
    for (int i = 0; i < 200; ++i) {
        in.l[i] = burst.l[i];
        in.r[i] = burst.r[i];
    }
    // Delay 1 ms, feedback 0,5: gema menyusut 0,5 tiap 48 frame, melewati 1e-38 sebelum frame 7000.
    const GraphDesc g = delayGraph(1.0f, 0.5f, 0.3f);

    const std::string path = tmpPath("parity");
    RenderResult offlineResult;
    std::thread offlineThread([&] {
        WavFloatSink sink(path);
        offlineResult = renderOffline(g, memSource(in), sink, {}, nullptr, nullptr);
    });

    std::vector<float> rtL, rtR;
    int latency = 0, tail = 0;
    std::thread rtThread([&] {
        ScopedFlushToZero ftz;
        EngineCore e;
        e.setFirstGraphImmediate(true);
        GraphError err;
        e.setGraph(g, &err);
        e.setSource(memSource(in));
        e.play();
        latency = e.graphLatencyFrames();
        tail = e.graphTailFrames();
        const int64_t want = latency + n + tail;
        uint32_t s = 99;
        std::vector<float> bl(2048), br(2048);
        while (static_cast<int64_t>(rtL.size()) < want) {
            s = s * 1664525u + 1013904223u;
            const int size = 1 + static_cast<int>((s >> 8) % 2048);
            e.renderBlock(bl.data(), br.data(), size);
            rtL.insert(rtL.end(), bl.begin(), bl.begin() + size);
            rtR.insert(rtR.end(), br.begin(), br.begin() + size);
        }
    });
    offlineThread.join();
    rtThread.join();

    CHECK(offlineResult.status == RenderResult::Status::Ok);
    const WavInfo w = readWav(path);
    CHECK(w.ok);
    const size_t count = static_cast<size_t>(n + tail);
    CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), static_cast<int64_t>(count));
    if (w.pcm.l.size() == count && rtL.size() >= static_cast<size_t>(latency) + count) {
        CHECK(std::memcmp(w.pcm.l.data(), rtL.data() + latency, count * sizeof(float)) == 0);
        CHECK(std::memcmp(w.pcm.r.data(), rtR.data() + latency, count * sizeof(float)) == 0);
    } else {
        CHECK(false);
    }
    // Sinyal uji memang menjangkau daerah denormal: setelah di-flush nilainya tepat nol, bukan sisa kecil.
    bool reachedZero = false;
    for (size_t i = count - 2000; i < count; ++i)
        if (w.pcm.l[i] == 0.0f) reachedZero = true;
    CHECK(reachedZero);
    std::remove(path.c_str());
}

TEST(start_and_end_range) {
    const std::string path = tmpPath("range");
    const Pcm in = randomPcm(10000);
    WavFloatSink sink(path);
    RenderOptions o;
    o.startFrame = 1000;
    o.endFrame = 5000;
    const RenderResult r = renderOffline(gainGraph(0.0f), memSource(in), sink, o, nullptr, nullptr);
    CHECK(r.status == RenderResult::Status::Ok);
    CHECK_EQ(r.framesWritten, 4000);
    const WavInfo w = readWav(path);
    CHECK(w.ok);
    CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), 4000);
    if (w.pcm.l.size() == 4000) {
        double worst = 0.0;
        for (size_t i = 0; i < 4000; ++i) {
            worst = std::max(worst, static_cast<double>(std::fabs(w.pcm.l[i] - in.l[1000 + i])));
            worst = std::max(worst, static_cast<double>(std::fabs(w.pcm.r[i] - in.r[1000 + i])));
        }
        CHECK(worst < 1e-6);
    }
    std::remove(path.c_str());
}

TEST(bad_range_is_rejected_without_file) {
    const std::string path = tmpPath("badrange");
    std::remove(path.c_str());
    std::remove((path + ".part").c_str());
    const Pcm in = randomPcm(1000);
    {
        WavFloatSink sink(path);
        RenderOptions o;
        o.startFrame = 800;
        o.endFrame = 200;
        const RenderResult r = renderOffline(gainGraph(0.0f), memSource(in), sink, o, nullptr, nullptr);
        CHECK(r.status == RenderResult::Status::BadInput);
        CHECK(!r.message.empty());
    }
    {
        WavFloatSink sink(path);
        RenderOptions o;
        o.startFrame = -3;
        const RenderResult r = renderOffline(gainGraph(0.0f), memSource(in), sink, o, nullptr, nullptr);
        CHECK(r.status == RenderResult::Status::BadInput);
    }
    {
        // Graf tidak valid (tanpa Output) ditolak sebelum menulis apa pun.
        GraphDesc bad;
        bad.nodes = {mk(0, kSource)};
        WavFloatSink sink(path);
        const RenderResult r = renderOffline(bad, memSource(in), sink, {}, nullptr, nullptr);
        CHECK(r.status == RenderResult::Status::BadInput);
    }
    CHECK(!exists(path));
    CHECK(!exists(path + ".part"));
}

TEST(empty_and_tiny_sources) {
    for (const int64_t frames : {int64_t{0}, int64_t{1}, int64_t{1023}}) {
        const Pcm in = randomPcm(frames);
        {
            const std::string path = tmpPath("tinygain");
            WavFloatSink sink(path);
            const RenderResult r = renderOffline(gainGraph(0.0f), memSource(in), sink, {}, nullptr, nullptr);
            CHECK(r.status == RenderResult::Status::Ok);
            CHECK_EQ(r.framesWritten, frames);
            const WavInfo w = readWav(path);
            CHECK(w.ok);
            CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), frames);
            std::remove(path.c_str());
        }
        {
            const std::string path = tmpPath("tinydelay");
            WavFloatSink sink(path);
            const RenderResult r = renderOffline(delayGraph(10.0f, 0.5f, 0.3f), memSource(in), sink, {}, nullptr, nullptr);
            CHECK(r.status == RenderResult::Status::Ok);
            CHECK_EQ(r.framesWritten, frames + 7680);
            const WavInfo w = readWav(path);
            CHECK(w.ok);
            CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), frames + 7680);
            std::remove(path.c_str());
        }
    }
}

TEST(cancel_stops_and_removes_file) {
    const std::string path = tmpPath("cancel");
    std::remove(path.c_str());
    std::remove((path + ".part").c_str());
    const Pcm in = randomPcm(3000000);  // ~62 detik; sink diperlambat supaya render cukup lama
    WavFloatSink wav(path);
    ProbeSink sink(wav, nullptr, 300);
    std::atomic<bool> cancel{false};
    std::atomic<float> progress{0.0f};
    std::atomic<int64_t> cancelAtNanos{0};
    std::thread canceller([&] {
        std::this_thread::sleep_for(std::chrono::milliseconds(80));
        cancelAtNanos.store(std::chrono::steady_clock::now().time_since_epoch().count());
        cancel.store(true);
    });
    const RenderResult r = renderOffline(gainGraph(0.0f), memSource(in), sink, {}, &cancel, &progress);
    const int64_t returnedAt = std::chrono::steady_clock::now().time_since_epoch().count();
    canceller.join();
    CHECK(r.status == RenderResult::Status::Cancelled);
    CHECK(r.framesWritten < 3000000);
    const double ms = static_cast<double>(returnedAt - cancelAtNanos.load()) / 1e6;
    CHECK(ms < 100.0);
    CHECK(!exists(path));
    CHECK(!exists(path + ".part"));
}

TEST(io_error_returns_status_and_cleans_up) {
    const Pcm in = randomPcm(50000);
    {
        // Direktori tujuan tidak ada.
        const std::string path = "/tidak/ada/direktori/keluaran.wav";
        WavFloatSink sink(path);
        const RenderResult r = renderOffline(gainGraph(0.0f), memSource(in), sink, {}, nullptr, nullptr);
        CHECK(r.status == RenderResult::Status::IoError);
        CHECK(!exists(path));
    }
#if defined(__linux__)
    {
        // Disk penuh yang disimulasikan lewat batas ukuran berkas (RLIMIT_FSIZE): tulis gagal dengan EFBIG.
        const std::string path = tmpPath("full");
        std::remove(path.c_str());
        std::remove((path + ".part").c_str());
        const Pcm big = randomPcm(200000);  // 1,6 MB, jauh di atas batas 64 KB
        auto oldHandler = std::signal(SIGXFSZ, SIG_IGN);
        rlimit old{};
        getrlimit(RLIMIT_FSIZE, &old);
        rlimit lim = old;
        lim.rlim_cur = 64 * 1024;
        setrlimit(RLIMIT_FSIZE, &lim);
        RenderResult r;
        {
            WavFloatSink sink(path);
            r = renderOffline(gainGraph(0.0f), memSource(big), sink, {}, nullptr, nullptr);
        }
        setrlimit(RLIMIT_FSIZE, &old);
        std::signal(SIGXFSZ, oldHandler);
        CHECK(r.status == RenderResult::Status::IoError);
        CHECK(!exists(path));
        CHECK(!exists(path + ".part"));
    }
#endif
}

TEST(progress_is_monotonic_and_reaches_1) {
    const std::string path = tmpPath("progress");
    const Pcm in = randomPcm(100000);
    WavFloatSink wav(path);
    std::atomic<float> progress{0.0f};
    ProbeSink sink(wav, &progress);
    const RenderResult r = renderOffline(delayGraph(10.0f, 0.5f, 0.3f), memSource(in), sink, {}, nullptr, &progress);
    CHECK(r.status == RenderResult::Status::Ok);
    CHECK(sink.seen.size() > 10);
    bool monotonic = true;
    for (size_t i = 1; i < sink.seen.size(); ++i)
        if (sink.seen[i] < sink.seen[i - 1]) monotonic = false;
    CHECK(monotonic);
    CHECK(progress.load() == 1.0f);
    std::remove(path.c_str());
}

TEST(wav_header_is_valid) {
    const std::string path = tmpPath("header");
    const Pcm in = randomPcm(5000);
    WavFloatSink sink(path);
    const RenderResult r = renderOffline(gainGraph(0.0f), memSource(in), sink, {}, nullptr, nullptr);
    CHECK(r.status == RenderResult::Status::Ok);
    const WavInfo w = readWav(path);
    CHECK(w.ok);
    CHECK_EQ(static_cast<int>(w.format), 3);  // IEEE float
    CHECK_EQ(static_cast<int>(w.channels), 2);
    CHECK_EQ(static_cast<int>(w.rate), 48000);
    CHECK_EQ(static_cast<int>(w.bits), 32);
    CHECK_EQ(static_cast<int>(w.blockAlign), 8);
    CHECK_EQ(static_cast<int>(w.byteRate), 384000);
    CHECK_EQ(static_cast<int64_t>(w.dataSize), int64_t{5000} * 8);
    CHECK_EQ(static_cast<int64_t>(w.riffSize), w.fileSize - 8);
    CHECK_EQ(w.fileSize, int64_t{44} + 5000 * 8);
    std::remove(path.c_str());
}

// ---- Limiter di graf (latensi 240 frame) ----

TEST(limiter_graph_latency_reported) {
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kLimiter), mk(2, kOutput)};
    g.edges = {{0, 1, 0}, {1, 2, 0}};
    Pcm in = randomPcm(12000, 9090);
    for (auto& v : in.l) v *= 4.0f;  // melewati ceiling
    for (auto& v : in.r) v *= 4.0f;

    EngineCore e;
    e.setFirstGraphImmediate(true);
    GraphError err;
    CHECK(e.setGraph(g, &err));
    e.setSource(memSource(in));
    e.play();
    CHECK_EQ(e.graphLatencyFrames(), 240);
    CHECK_EQ(e.graphTailFrames(), 0);

    // Render offline membuang latensi 240 frame: panjang keluaran = panjang masukan.
    const std::string path = tmpPath("limiter_latency");
    WavFloatSink sink(path);
    const RenderResult r = renderOffline(g, memSource(in), sink, {}, nullptr, nullptr);
    CHECK(r.status == RenderResult::Status::Ok);
    CHECK_EQ(r.framesWritten, 12000);
    const WavInfo w = readWav(path);
    CHECK(w.ok);
    CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), 12000);

    // Jalur real-time memberi 240 frame senyap lebih dulu, lalu sama bit dengan hasil offline.
    std::vector<float> rtL, rtR, bl(1024), br(1024);
    while (rtL.size() < 12240) {
        e.renderBlock(bl.data(), br.data(), 1024);
        rtL.insert(rtL.end(), bl.begin(), bl.end());
        rtR.insert(rtR.end(), br.begin(), br.end());
    }
    if (w.pcm.l.size() == 12000) {
        for (int i = 0; i < 240; ++i) CHECK(rtL[static_cast<size_t>(i)] == 0.0f);
        CHECK(std::memcmp(w.pcm.l.data(), rtL.data() + 240, 12000 * sizeof(float)) == 0);
        CHECK(std::memcmp(w.pcm.r.data(), rtR.data() + 240, 12000 * sizeof(float)) == 0);
    }
    std::remove(path.c_str());
}

TEST(limiter_short_inputs) {
    // Review Focus 2: sumber 0 sampai 241 frame; panjang keluaran = panjang masukan, semua finite, ekspor tidak terpotong.
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kLimiter), mk(2, kOutput)};
    g.edges = {{0, 1, 0}, {1, 2, 0}};
    for (int64_t frames : {0, 1, 100, 239, 240, 241}) {
        Pcm in = randomPcm(frames, 5150 + static_cast<uint32_t>(frames));
        for (auto& v : in.l) v *= 4.0f;
        for (auto& v : in.r) v *= 4.0f;
        const std::string path = tmpPath("limiter_short");
        WavFloatSink sink(path);
        const RenderResult r = renderOffline(g, memSource(in), sink, {}, nullptr, nullptr);
        CHECK(r.status == RenderResult::Status::Ok);
        CHECK_EQ(r.framesWritten, frames);
        const WavInfo w = readWav(path);
        CHECK(w.ok);
        CHECK_EQ(static_cast<int64_t>(w.pcm.l.size()), frames);
        const float ceilingLin = std::pow(10.0f, -1.0f / 20.0f);
        for (size_t i = 0; i < w.pcm.l.size(); ++i) {
            CHECK(std::isfinite(w.pcm.l[i]) && std::isfinite(w.pcm.r[i]));
            CHECK(std::fabs(w.pcm.l[i]) <= ceilingLin + 1e-6f);
        }
        // Sinyal pendek tetap keluar utuh (bukan senyap): sampel terakhir masukan tidak hilang.
        if (frames > 0 && w.pcm.l.size() == static_cast<size_t>(frames)) {
            CHECK(w.pcm.l.back() != 0.0f);
        }
        std::remove(path.c_str());
    }
}
