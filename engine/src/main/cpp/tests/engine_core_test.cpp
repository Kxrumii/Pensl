// Tes EngineCore: render, ganti graf dan sumber, pesan parameter, transport, meter, dan capture.
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <new>
#include <thread>
#include <vector>

#include "../core/denormal.h"
#include "../engine/engine_core.h"
#include "../graph/graph_desc.h"
#include "../graph/node_registry.h"
#include "test_harness.h"

using namespace engine;

// ---- Penghitung alokasi: hanya menghitung saat g_counting menyala (satu thread tes). ----
namespace {
std::atomic<bool> g_counting{false};
std::atomic<long> g_allocs{0};
}  // namespace

// GCC salah mengira pasangan new/delete pengganti ini tidak cocok (new memakai malloc, delete memakai free).
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wmismatched-new-delete"
void* operator new(std::size_t size) {
    if (g_counting.load(std::memory_order_relaxed)) g_allocs.fetch_add(1, std::memory_order_relaxed);
    if (void* p = std::malloc(size ? size : 1)) return p;
    throw std::bad_alloc();
}
void operator delete(void* p) noexcept { std::free(p); }
void operator delete(void* p, std::size_t) noexcept { std::free(p); }
#pragma GCC diagnostic pop

namespace {

NodeDesc mk(int id, int type, std::vector<float> params = {}) {
    NodeDesc n;
    n.id = id;
    n.type = type;
    n.bypass = false;
    n.params = params.empty() ? (nodeInfo(type) ? nodeInfo(type)->defaults : std::vector<float>{}) : params;
    return n;
}

// Source -> Gain(db) -> Output. Node Gain berid 1.
GraphDesc gainGraph(float db) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain, {db}), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    return d;
}

GraphDesc passthroughGraph() {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kOutput)};
    d.edges = {{0, 1, 0}};
    return d;
}

struct Stereo {
    std::vector<float> l, r;
    explicit Stereo(size_t n = 0) : l(n, 0.0f), r(n, 0.0f) {}
};

Stereo cosine(size_t n, float freq, float amp) {
    Stereo s(n);
    for (size_t i = 0; i < n; ++i)
        s.l[i] = s.r[i] = amp * static_cast<float>(std::cos(2.0 * 3.14159265358979 * freq * static_cast<double>(i) / 48000.0));
    return s;
}

Stereo noise(size_t n, uint32_t seed, float amp = 0.5f) {
    Stereo s(n);
    uint32_t x = seed;
    auto next = [&]() {
        x = x * 1664525u + 1013904223u;
        return (static_cast<float>(x >> 8) / 8388608.0f - 1.0f) * amp;
    };
    for (size_t i = 0; i < n; ++i) {
        s.l[i] = next();
        s.r[i] = next();
    }
    return s;
}

Stereo dc(size_t n, float v) {
    Stereo s(n);
    std::fill(s.l.begin(), s.l.end(), v);
    std::fill(s.r.begin(), s.r.end(), v);
    return s;
}

std::unique_ptr<AudioSource> memSource(const Stereo& s, bool loop = false) {
    auto src = std::make_unique<MemorySource>(s.l, s.r);
    if (loop) src->setLoop(0, static_cast<int64_t>(s.l.size()));
    return src;
}

// Menyalakan engine (graf + sumber + play) dalam satu langkah.
void start(EngineCore& e, const GraphDesc& g, std::unique_ptr<AudioSource> src) {
    GraphError err = GraphError::Ok;
    CHECK(e.setGraph(g, &err));
    e.setSource(std::move(src));
    e.play();
}

// Render `total` frame dalam potongan `block`, menambah ke `out`.
void renderInto(EngineCore& e, Stereo& out, size_t total, int block) {
    const size_t base = out.l.size();
    out.l.resize(base + total);
    out.r.resize(base + total);
    for (size_t pos = 0; pos < total; pos += static_cast<size_t>(block)) {
        const int n = static_cast<int>(std::min<size_t>(static_cast<size_t>(block), total - pos));
        e.renderBlock(out.l.data() + base + pos, out.r.data() + base + pos, n);
    }
}

float maxStep(const Stereo& s, size_t from = 1) {
    float m = 0.0f;
    for (size_t i = std::max<size_t>(from, 1); i < s.l.size(); ++i) m = std::max(m, std::fabs(s.l[i] - s.l[i - 1]));
    return m;
}

bool bitEqual(const std::vector<float>& a, const std::vector<float>& b) {
    return a.size() == b.size() && std::memcmp(a.data(), b.data(), a.size() * sizeof(float)) == 0;
}

bool allFinite(const Stereo& s) {
    for (size_t i = 0; i < s.l.size(); ++i)
        if (!std::isfinite(s.l[i]) || !std::isfinite(s.r[i])) return false;
    return true;
}

constexpr float kMinus6 = -6.0206f;

}  // namespace

TEST(swap_graph_has_no_click) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = cosine(20000, 440.0f, 0.5f);
    start(e, gainGraph(0.0f), memSource(in));
    Stereo out;
    renderInto(e, out, 19 * 256, 256);
    const size_t swapAt = out.l.size();
    GraphError err;
    CHECK(e.setGraph(gainGraph(kMinus6), &err));
    renderInto(e, out, 4096, 256);
    CHECK(maxStep(out) < 0.04f);
    for (size_t i = swapAt + 960 + 256; i < out.l.size(); ++i) CHECK_NEAR(out.l[i], 0.5f * in.l[i], 1e-4);
    for (size_t i = 960; i < swapAt; ++i) CHECK(out.l[i] == in.l[i]);  // 0 dB: persis (setelah fade-in graf pertama)
}

TEST(first_graph_fades_in_without_click) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = cosine(5000, 440.0f, 0.5f);
    start(e, passthroughGraph(), memSource(in));
    Stereo out;
    renderInto(e, out, 3000, 256);
    CHECK(std::fabs(out.l[0]) < 0.01f);  // mulai dari senyap
    CHECK(maxStep(out) < 0.04f);
    CHECK(out.l[2999] == in.l[2999]);
}

TEST(param_sent_right_after_set_graph_reaches_new_graph) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = cosine(8000, 440.0f, 0.5f);
    GraphError err;
    CHECK(e.setGraph(gainGraph(0.0f), &err));
    CHECK(e.setParam(1, 0, kMinus6));  // diantrekan setelah setGraph, sebelum graf diambil thread audio
    e.setSource(memSource(in));
    e.play();
    Stereo out;
    renderInto(e, out, 4000, 256);
    for (size_t i = 960 + 480; i < out.l.size(); ++i) CHECK_NEAR(out.l[i], 0.5f * in.l[i], 1e-4);
}

TEST(param_change_has_no_click) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = cosine(20000, 440.0f, 0.5f);
    start(e, gainGraph(0.0f), memSource(in));
    Stereo out;
    renderInto(e, out, 2048, 256);
    const size_t at = out.l.size();
    CHECK(e.setParam(1, 0, -60.0f));
    renderInto(e, out, 2048, 256);
    CHECK(maxStep(out) < 0.04f);
    for (size_t i = at + 480; i < out.l.size(); ++i) CHECK_NEAR(out.l[i], 0.001f * in.l[i], 1e-5);
}

TEST(global_bypass_crossfades_without_click) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = cosine(20000, 440.0f, 0.5f);
    start(e, gainGraph(-60.0f), memSource(in));
    Stereo out;
    renderInto(e, out, 2048, 256);
    const size_t at = out.l.size();
    CHECK(e.setGlobalBypass(true));
    renderInto(e, out, 4096, 256);
    CHECK(maxStep(out) < 0.04f);
    for (size_t i = at + 960; i < out.l.size(); ++i) CHECK(out.l[i] == in.l[i]);
    // Dan kembali ke graf tanpa klik.
    const size_t back = out.l.size();
    CHECK(e.setGlobalBypass(false));
    renderInto(e, out, 4096, 256);
    CHECK(maxStep(out, back - 1) < 0.04f);
    for (size_t i = back + 960; i < out.l.size(); ++i) CHECK_NEAR(out.l[i], 0.001f * in.l[i], 1e-5);
}

// RMS terendah pada jendela satu periode (480 frame = satu periode 100 Hz) di rentang [from, to).
float minWindowRms(const std::vector<float>& x, size_t from, size_t to, size_t window) {
    float lowest = 1e9f;
    for (size_t s = from; s + window <= to; s += 16) {
        double acc = 0.0;
        for (size_t i = s; i < s + window; ++i) acc += static_cast<double>(x[i]) * x[i];
        lowest = std::min(lowest, static_cast<float>(std::sqrt(acc / static_cast<double>(window))));
    }
    return lowest;
}

TEST(global_bypass_compensates_graph_latency) {
    // Review Task 7 I2: graf dengan Limiter menunda 240 frame. Bypass global yang memadukan keluaran graf (tertunda)
    // dengan sumber mentah (tidak tertunda) membuat filter sisir; di 100 Hz selisih 240 frame = setengah periode,
    // jadi level jatuh hampir nol di tengah crossfade. Jalur kering harus ikut tertunda sebesar latensi graf.
    ScopedFlushToZero ftz;
    EngineCore e;
    const Stereo in = cosine(19200, 100.0f, 0.3f);
    GraphDesc g;
    g.nodes = {mk(0, kSource), mk(1, kLimiter), mk(2, kOutput)};
    g.edges = {{0, 1, 0}, {1, 2, 0}};
    start(e, g, memSource(in));
    Stereo out;
    renderInto(e, out, 2400, 256);
    CHECK_EQ(e.graphLatencyFrames(), 240);
    const float rmsRef = 0.3f / std::sqrt(2.0f);
    const size_t at = out.l.size();
    CHECK(e.setGlobalBypass(true));
    renderInto(e, out, 4800, 256);
    const float dipOn = minWindowRms(out.l, at, at + 2400, 480);
    std::printf("    RMS terendah saat bypass nyala: %.4f (acuan %.4f)\n", static_cast<double>(dipOn), static_cast<double>(rmsRef));
    CHECK(dipOn > rmsRef * 0.97f);
    // Setelah settle, keluaran = sumber tertunda sebesar latensi graf (selaras dengan jalur graf).
    for (size_t i = at + 1200; i < out.l.size(); ++i) CHECK_NEAR(out.l[i], in.l[i - 240], 1e-6);
    const size_t back = out.l.size();
    CHECK(e.setGlobalBypass(false));
    renderInto(e, out, 4800, 256);
    const float dipOff = minWindowRms(out.l, back, back + 2400, 480);
    std::printf("    RMS terendah saat bypass mati: %.4f\n", static_cast<double>(dipOff));
    CHECK(dipOff > rmsRef * 0.97f);
}

TEST(rapid_swaps_do_not_leak_or_crash) {
    EngineCore e;
    start(e, gainGraph(0.0f), memSource(dc(48000, 1.0f), true));
    std::atomic<bool> stop{false};
    std::atomic<bool> bad{false};
    std::thread renderer([&] {
        ScopedFlushToZero ftz;
        std::vector<float> l(256), r(256);
        while (!stop.load()) {
            e.renderBlock(l.data(), r.data(), 256);
            for (int i = 0; i < 256; ++i)
                if (!std::isfinite(l[i]) || l[i] < -0.01f || l[i] > 1.01f) bad = true;
            std::this_thread::sleep_for(std::chrono::microseconds(200));
        }
    });
    GraphError err;
    for (int i = 0; i < 10; ++i) {
        CHECK(e.setGraph(gainGraph(i % 2 == 0 ? -3.0f : -9.0f), &err));
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    CHECK(e.setGraph(gainGraph(kMinus6), &err));  // graf terakhir
    std::this_thread::sleep_for(std::chrono::milliseconds(80));
    stop = true;
    renderer.join();
    CHECK(!bad.load());
    ScopedFlushToZero ftz;
    Stereo out;
    renderInto(e, out, 3000, 256);
    CHECK_NEAR(out.l[2999], 0.5f, 1e-4);
}

TEST(swap_source_while_rendering) {
    EngineCore e;
    start(e, gainGraph(0.0f), memSource(dc(48000, 0.1f), true));
    std::atomic<bool> stop{false};
    std::thread renderer([&] {
        ScopedFlushToZero ftz;
        std::vector<float> l(256), r(256);
        while (!stop.load()) {
            e.renderBlock(l.data(), r.data(), 256);
            std::this_thread::sleep_for(std::chrono::microseconds(200));
        }
    });
    for (int i = 0; i < 10; ++i) {
        e.setSource(memSource(dc(48000, 0.1f * static_cast<float>(i + 1)), true));
        std::this_thread::sleep_for(std::chrono::milliseconds(8));
    }
    e.setSource(memSource(dc(48000, 0.25f), true));  // sumber terakhir
    std::this_thread::sleep_for(std::chrono::milliseconds(60));
    stop = true;
    renderer.join();
    ScopedFlushToZero ftz;
    Stereo out;
    renderInto(e, out, 2000, 256);
    CHECK_NEAR(out.l[1999], 0.25f, 1e-6);
}

TEST(render_is_block_size_invariant) {
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain, {-3.0f}), mk(2, kDelay, {25.3f, 0.6f, 0.5f}), mk(3, kPan, {0.4f}),
               mk(4, kPan, {-0.7f}), mk(5, kMix, {1.0f, 0.5f, 1.0f, 1.0f}), mk(6, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {2, 3, 0}, {0, 4, 0}, {3, 5, 0}, {4, 5, 1}, {5, 6, 0}};
    Stereo in = noise(20000, 5);
    Stereo ref;
    bool first = true;
    for (int block : {1, 7, 192, 256, 480, 1024, 2048}) {
        ScopedFlushToZero ftz;
        EngineCore e;
        start(e, d, memSource(in));
        CHECK(e.setParam(1, 0, -9.0f));
        CHECK(e.setNodeBypass(4, true));
        Stereo out;
        renderInto(e, out, 10000, block);
        if (first) {
            ref = out;
            first = false;
        } else {
            CHECK(bitEqual(ref.l, out.l));
            CHECK(bitEqual(ref.r, out.r));
        }
    }
}

TEST(no_heap_allocation_in_render_block) {
    ScopedFlushToZero ftz;
    EngineCore e;
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kDelay, {30.0f, 0.5f, 0.5f}), mk(2, kGain), mk(3, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {2, 3, 0}};
    Stereo in = noise(60000, 8);
    start(e, d, memSource(in, true));
    e.enableCapture(0);
    std::vector<float> l(2048), r(2048);
    for (int i = 0; i < 20; ++i) e.renderBlock(l.data(), r.data(), 512);  // pemanasan
    GraphError err;
    CHECK(e.setGraph(gainGraph(-3.0f), &err));  // alokasi di thread kontrol, sebelum jendela hitung
    uint32_t x = 12345;
    g_allocs = 0;
    g_counting = true;
    for (int i = 0; i < 1000; ++i) {
        x = x * 1664525u + 1013904223u;
        const int n = 1 + static_cast<int>((x >> 8) % 2048);
        if (i % 50 == 0) e.setParam(1, 0, static_cast<float>(i % 40) - 30.0f);
        e.renderBlock(l.data(), r.data(), n);
    }
    g_counting = false;
    CHECK_EQ(static_cast<int>(g_allocs.load()), 0);
}

TEST(param_messages_sanitized) {
    ScopedFlushToZero ftz;
    EngineCore e;
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kGain), mk(2, kDelay), mk(3, kPan), mk(4, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}, {2, 3, 0}, {3, 4, 0}};
    start(e, d, memSource(noise(30000, 3), true));
    const float bad[] = {std::nanf(""), std::numeric_limits<float>::infinity(),
                         -std::numeric_limits<float>::infinity(), -1e9f, 1e9f};
    Stereo out;
    for (float v : bad) {
        CHECK(e.setParam(1, 0, v));
        CHECK(e.setParam(2, 0, v));
        CHECK(e.setParam(2, 1, v));
        CHECK(e.setParam(2, 2, v));
        CHECK(e.setParam(3, 0, v));
        renderInto(e, out, 3000, 256);
    }
    CHECK(allFinite(out));
}

TEST(meters_report_peak_and_rms) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo cycle(480);  // tepat satu siklus 100 Hz: RMS = 0.5 / sqrt(2)
    for (size_t i = 0; i < 480; ++i)
        cycle.l[i] = cycle.r[i] = 0.5f * static_cast<float>(std::sin(2.0 * 3.14159265358979 * 100.0 * static_cast<double>(i) / 48000.0));
    start(e, passthroughGraph(), memSource(cycle, true));
    Stereo warm;
    renderInto(e, warm, 960, 480);  // melewati fade-in graf pertama
    e.meters();                     // buang puncak sebelumnya
    Stereo out;
    renderInto(e, out, 480, 480);
    Meters m = e.meters();
    CHECK_NEAR(m.peakL, 0.5f, 1e-3);
    CHECK_NEAR(m.peakR, 0.5f, 1e-3);
    CHECK_NEAR(m.rmsL, 0.35355f, 1e-3);
    CHECK_NEAR(m.rmsR, 0.35355f, 1e-3);
    Meters again = e.meters();
    CHECK_NEAR(again.peakL, 0.0f, 1e-9);  // puncak direset setelah dibaca
}

TEST(finished_after_tail) {
    ScopedFlushToZero ftz;
    EngineCore e;
    GraphDesc d;
    d.nodes = {mk(0, kSource), mk(1, kDelay, {10.0f, 0.5f, 0.5f}), mk(2, kOutput)};
    d.edges = {{0, 1, 0}, {1, 2, 0}};
    start(e, d, memSource(noise(1000, 4)));
    CHECK_EQ(e.graphTailFrames(), 7680);
    Stereo out;
    size_t total = 0;
    while (total < 1000 + 7680 - 1) {
        renderInto(e, out, 1, 1);
        ++total;
        CHECK(!e.finished());
    }
    renderInto(e, out, 1, 1);  // frame ke 1000 + 7680
    CHECK(e.finished());
}

TEST(capture_copies_output) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = noise(5000, 6);
    e.enableCapture(4000);
    start(e, gainGraph(kMinus6), memSource(in, true));
    Stereo out;
    renderInto(e, out, 1500, 300);
    std::vector<float> cap(2 * 1500, -9.0f);
    CHECK_EQ(e.readCapture(cap.data(), 1500), 1500);
    for (int i = 0; i < 1500; ++i) {
        CHECK(cap[2 * i] == out.l[i]);
        CHECK(cap[2 * i + 1] == out.r[i]);
    }
    renderInto(e, out, 3000, 300);  // melewati kapasitas 4000: berhenti merekam, tidak menimpa
    std::vector<float> cap2(2 * 4000);
    const int got = e.readCapture(cap2.data(), 4000);
    CHECK_EQ(got, 2500);  // sisa sampai kapasitas penuh
}

TEST(enable_capture_after_render_started_is_rejected) {
    // Review akhir: enableCapture setelah thread audio berjalan mengalokasikan ulang buffer yang sedang ditulis.
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = noise(5000, 6);
    CHECK(e.enableCapture(1000));
    start(e, gainGraph(kMinus6), memSource(in, true));
    Stereo out;
    renderInto(e, out, 500, 300);
    CHECK(!e.enableCapture(100000));  // ditolak: render sudah berjalan
    renderInto(e, out, 800, 300);     // lewat kapasitas lama (1000): tetap berhenti di 1000, tidak menimpa
    std::vector<float> cap(2 * 4000);
    CHECK_EQ(e.readCapture(cap.data(), 4000), 1000);
}

TEST(paused_outputs_silence_and_keeps_position) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo in = cosine(20000, 440.0f, 0.5f);
    GraphError err;
    CHECK(e.setGraph(passthroughGraph(), &err));
    e.setSource(memSource(in));
    Stereo out;
    renderInto(e, out, 500, 100);  // belum play
    for (float v : out.l) CHECK(v == 0.0f);
    CHECK_EQ(static_cast<int>(e.positionFrames()), 0);
    e.play();
    renderInto(e, out, 480, 96);
    CHECK_EQ(static_cast<int>(e.positionFrames()), 480);
    e.pause();
    Stereo paused;
    renderInto(e, paused, 1000, 128);
    for (float v : paused.l) CHECK(v == 0.0f);
    CHECK_EQ(static_cast<int>(e.positionFrames()), 480);
}

TEST(seek_and_loop_messages_reach_source) {
    ScopedFlushToZero ftz;
    EngineCore e;
    Stereo ramp(2000);
    for (size_t i = 0; i < 2000; ++i) ramp.l[i] = ramp.r[i] = static_cast<float>(i) * 1e-4f;
    start(e, passthroughGraph(), memSource(ramp));
    Stereo warm;
    renderInto(e, warm, 1000, 100);
    CHECK(e.seek(300));
    Stereo out;
    renderInto(e, out, 10, 10);
    CHECK_NEAR(out.l[0], 300 * 1e-4f, 1e-6);
    CHECK(e.setLoop(500, 510));
    CHECK(e.seek(500));
    Stereo looped;
    renderInto(e, looped, 100, 100);
    for (size_t i = 0; i < 100; ++i) CHECK(looped.l[i] >= 500 * 1e-4f - 1e-6f && looped.l[i] < 510 * 1e-4f - 1e-6f);
    CHECK(e.clearLoop());
    Stereo after;
    renderInto(e, after, 40, 40);
    CHECK(after.l[39] >= 510 * 1e-4f - 1e-6f);  // loop dimatikan: pemutaran melanjutkan melewati 510
}

TEST(queue_full_returns_false_instead_of_blocking) {
    EngineCore e;
    GraphError err;
    CHECK(e.setGraph(gainGraph(0.0f), &err));
    int accepted = 0;
    for (int i = 0; i < 1100; ++i)
        if (e.setParam(1, 0, 0.0f)) ++accepted;
    CHECK_EQ(accepted, 1022);  // kapasitas 1023, satu slot dipakai pesan graf
    // Graf dan sumber ikut antrean yang sama: penuh berarti ditolak, bukan hilang atau memblokir.
    GraphError full = GraphError::Ok;
    CHECK(!e.setGraph(gainGraph(0.0f), &full));
    CHECK(full == GraphError::QueueFull);
    CHECK(!e.setSource(std::make_unique<MemorySource>(std::vector<float>(10, 0.0f), std::vector<float>(10, 0.0f))));
}

namespace {
class StallSource : public AudioSource {
public:
    int64_t totalFrames() const override { return 1 << 20; }
    int read(float*, float*, int) override { return 0; }  // belum siap: tidak ada data, bukan eof
    void seek(int64_t) override {}
    void setLoop(int64_t, int64_t) override {}
    void clearLoop() override {}
    bool eof() const override { return false; }
    int64_t position() const override { return 0; }
    void setBlocking(bool) override {}
};
}  // namespace

TEST(unready_source_is_silent_and_counts_underruns) {
    ScopedFlushToZero ftz;
    EngineCore e;
    GraphError err;
    CHECK(e.setGraph(passthroughGraph(), &err));
    e.setSource(std::make_unique<StallSource>());
    e.play();
    Stereo out;
    renderInto(e, out, 1000, 250);
    for (float v : out.l) CHECK(v == 0.0f);
    Stats s = e.stats();
    CHECK_EQ(static_cast<int>(s.callbacks), 4);
    CHECK_EQ(static_cast<int>(s.underrunFrames), 1000);
    CHECK(!e.finished());
}

TEST(swap_cuts_old_tail_within_crossfade_without_click) {
    ScopedFlushToZero ftz;
    EngineCore e;
    // Sumber: semburan sinus berjendela Hann 4000 frame, lalu hening. Delay 200 ms (feedback 0,9, wet penuh).
    Stereo burst(48000);
    for (size_t i = 0; i < 4000; ++i) {
        const double w = 0.5 * (1.0 - std::cos(2.0 * 3.14159265358979 * static_cast<double>(i) / 3999.0));
        burst.l[i] = burst.r[i] = 0.5f * static_cast<float>(w * std::sin(2.0 * 3.14159265358979 * 440.0 * static_cast<double>(i) / 48000.0));
    }
    GraphDesc a;
    a.nodes = {mk(0, kSource), mk(1, kDelay, {200.0f, 0.9f, 1.0f}), mk(2, kOutput)};
    a.edges = {{0, 1, 0}, {1, 2, 0}};
    start(e, a, memSource(burst));
    Stereo out;
    renderInto(e, out, 82 * 256, 256);  // 20992: gema kedua (19200..23200) sedang berbunyi
    float ringing = 0.0f;
    for (size_t i = out.l.size() - 256; i < out.l.size(); ++i) ringing = std::max(ringing, std::fabs(out.l[i]));
    CHECK(ringing > 0.01f);
    const size_t swapAt = out.l.size();
    GraphError err;
    CHECK(e.setGraph(gainGraph(0.0f), &err));  // graf lain tanpa ekor
    renderInto(e, out, 4096, 256);
    CHECK(maxStep(out) < 0.04f);
    for (size_t i = swapAt + 960 + 256; i < out.l.size(); ++i) CHECK(out.l[i] == 0.0f);
}

// Render offline membutuhkan graf pertama yang langsung aktif (tanpa fade-in dari senyap), supaya keluaran
// tepat sama dengan hasil proses graf. Perilaku bawaan (fade-in) dipakai pratinjau.
TEST(first_graph_immediate_has_no_fade_in) {
    for (const bool immediate : {false, true}) {
        EngineCore e;
        e.setFirstGraphImmediate(immediate);
        GraphError err;
        CHECK(e.setGraph(gainGraph(0.0f), &err));
        e.setSource(std::make_unique<MemorySource>(std::vector<float>(4000, 1.0f), std::vector<float>(4000, 1.0f)));
        e.play();
        std::vector<float> l(1024), r(1024);
        ScopedFlushToZero ftz;
        e.renderBlock(l.data(), r.data(), 1024);
        if (immediate) {
            CHECK_NEAR(l[0], 1.0, 1e-6);
            CHECK_NEAR(r[0], 1.0, 1e-6);
            CHECK_NEAR(l[500], 1.0, 1e-6);
        } else {
            CHECK(l[0] < 0.01f);  // fade-in dari senyap
            CHECK(l[500] < 1.0f);
        }
    }
}

// ---- Urutan pesan kontrol terhadap serah-terima graf dan sumber (temuan review Task 1-5) ----

namespace {
// Nilai akhir keluaran kiri setelah merender `frames` frame dari sumber DC 1,0.
float finalLevel(EngineCore& e, int frames) {
    Stereo out;
    renderInto(e, out, static_cast<size_t>(frames), 256);
    return out.l.back();
}
}  // namespace

TEST(param_reaches_graph_set_during_crossfade) {
    ScopedFlushToZero ftz;
    EngineCore e;
    start(e, gainGraph(0.0f), memSource(dc(40000, 1.0f)));
    Stereo out;
    renderInto(e, out, 256, 256);  // graf A masih fade-in (crossfade berjalan)
    GraphError err;
    CHECK(e.setGraph(gainGraph(0.0f), &err));  // graf B menunggu karena A belum selesai crossfade
    CHECK(e.setParam(1, 0, -6.0206f));         // harus sampai ke B, bukan hanya ke A
    CHECK_NEAR(finalLevel(e, 8192), 0.5, 1e-3);
}

TEST(param_reaches_graph_set_while_paused) {
    ScopedFlushToZero ftz;
    EngineCore e;
    GraphError err;
    CHECK(e.setGraph(gainGraph(0.0f), &err));
    e.setSource(memSource(dc(40000, 1.0f)));
    Stereo silent;
    renderInto(e, silent, 512, 256);  // jeda: pesan tetap diproses, crossfade graf A tidak maju
    CHECK(e.setGraph(gainGraph(0.0f), &err));
    renderInto(e, silent, 512, 256);
    CHECK(e.setParam(1, 0, -6.0206f));
    renderInto(e, silent, 512, 256);
    e.play();
    CHECK_NEAR(finalLevel(e, 8192), 0.5, 1e-3);
}

TEST(param_reaches_last_of_two_rapid_graphs) {
    ScopedFlushToZero ftz;
    EngineCore e;
    start(e, gainGraph(0.0f), memSource(dc(40000, 1.0f)));
    GraphError err;
    CHECK(e.setGraph(gainGraph(0.0f), &err));
    CHECK(e.setGraph(gainGraph(0.0f), &err));
    CHECK(e.setParam(1, 0, -6.0206f));
    CHECK_NEAR(finalLevel(e, 8192), 0.5, 1e-3);
}

TEST(seek_after_set_source_applies_to_new_source) {
    ScopedFlushToZero ftz;
    EngineCore e;
    e.setFirstGraphImmediate(true);
    start(e, gainGraph(0.0f), memSource(dc(20000, 0.25f)));
    Stereo out;
    renderInto(e, out, 512, 256);
    Stereo ramp(20000);
    for (size_t i = 0; i < ramp.l.size(); ++i) ramp.l[i] = ramp.r[i] = static_cast<float>(i) / 20000.0f;
    e.setSource(std::make_unique<MemorySource>(ramp.l, ramp.r));
    CHECK(e.seek(5000));
    Stereo after;
    renderInto(e, after, 256, 256);
    CHECK_NEAR(after.l[0], 0.25, 1e-5);  // 5000 / 20000
}

// Tekanan serah-terima: thread kontrol mengganti graf, sumber, dan parameter tanpa jeda sementara thread audio
// merender terus. Tujuannya menekan jalur graf tertunda, pensiun, dan pesan tertahan di bawah ASan dan TSan.
TEST(control_storm_while_rendering_is_safe) {
    EngineCore e;
    GraphError err;
    CHECK(e.setGraph(gainGraph(0.0f), &err));
    e.setSource(memSource(noise(20000, 5), true));
    e.play();
    std::atomic<bool> stop{false};
    std::atomic<long> blocks{0};
    std::thread audio([&] {
        ScopedFlushToZero ftz;
        std::vector<float> l(256), r(256);
        while (!stop.load()) {
            e.renderBlock(l.data(), r.data(), 256);
            blocks.fetch_add(1);
        }
    });
    uint32_t s = 7;
    for (int i = 0; i < 4000; ++i) {
        s = s * 1664525u + 1013904223u;
        switch ((s >> 12) % 6) {
            case 0: e.setGraph(gainGraph(static_cast<float>((s >> 4) % 12) - 6.0f), &err); break;
            case 1: e.setSource(memSource(noise(5000 + (s >> 8) % 5000, s), true)); break;
            case 2: e.setParam(1, 0, static_cast<float>((s >> 5) % 20) - 10.0f); break;
            case 3: e.seek((s >> 6) % 4000); break;
            case 4: e.setLoop(10, 3000); break;
            default: e.setGlobalBypass((s >> 9) % 2 == 0); break;
        }
        if (i % 50 == 0) std::this_thread::yield();
    }
    const long seen = blocks.load();
    for (int i = 0; i < 2000 && blocks.load() < seen + 20; ++i) std::this_thread::sleep_for(std::chrono::milliseconds(1));
    stop.store(true);
    audio.join();
    CHECK(blocks.load() > 20);
    // Setelah badai, graf dan sumber terakhir tetap bisa dipakai.
    CHECK(e.setGraph(gainGraph(0.0f), &err));
}

// ---- Temuan review kedua: burst penggantian saat thread audio berhenti sebentar ----

namespace {
Stereo rampSignal(size_t n) {
    Stereo s(n);
    for (size_t i = 0; i < n; ++i) s.l[i] = s.r[i] = static_cast<float>(i) * 1e-6f;
    return s;
}
}  // namespace

TEST(burst_of_graph_swaps_does_not_block_later_messages) {
    ScopedFlushToZero ftz;
    EngineCore e;
    e.setFirstGraphImmediate(true);
    start(e, gainGraph(0.0f), memSource(rampSignal(400000)));
    Stereo out;
    renderInto(e, out, 2048, 256);
    // Stream berhenti sebentar (mis. dibuka ulang): kontrol terus mengganti graf tanpa ada yang merender.
    GraphError err;
    for (int i = 0; i < 12; ++i) CHECK(e.setGraph(gainGraph(0.0f), &err));
    CHECK(e.seek(1000));
    renderInto(e, out, 4096, 256);
    CHECK_EQ(e.positionFrames(), 1000 + 4096);
}

TEST(burst_of_source_swaps_does_not_block_later_messages) {
    ScopedFlushToZero ftz;
    EngineCore e;
    e.setFirstGraphImmediate(true);
    start(e, gainGraph(0.0f), memSource(rampSignal(400000)));
    Stereo out;
    renderInto(e, out, 2048, 256);
    for (int i = 0; i < 12; ++i) CHECK(e.setSource(memSource(rampSignal(400000))));
    CHECK(e.seek(1000));
    renderInto(e, out, 4096, 256);
    CHECK_EQ(e.positionFrames(), 1000 + 4096);
}

TEST(rejected_set_graph_keeps_published_tail_and_latency) {
    EngineCore e;
    GraphError err;
    GraphDesc delay;
    delay.nodes = {mk(0, kSource), mk(1, kDelay, {10.0f, 0.5f, 0.3f}), mk(2, kOutput)};
    delay.edges = {{0, 1, 0}, {1, 2, 0}};
    CHECK(e.setGraph(delay, &err));
    const int tail = e.graphTailFrames();
    CHECK_EQ(tail, 7680);
    while (e.setParam(1, 0, 10.0f)) {
    }
    GraphDesc longTail;
    longTail.nodes = {mk(0, kSource), mk(1, kDelay, {2000.0f, 0.9f, 1.0f}), mk(2, kOutput)};
    longTail.edges = {{0, 1, 0}, {1, 2, 0}};
    CHECK(!e.setGraph(longTail, &err));
    CHECK(err == GraphError::QueueFull);
    CHECK_EQ(e.graphTailFrames(), tail);  // graf yang ditolak tidak boleh mengubah info yang dipublikasikan
}
