#include <unistd.h>

#include <chrono>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <string>
#include <thread>
#include <vector>

#include "io/chunked_file_source.h"
#include "io/pcm_cache.h"
#include "test_harness.h"

using namespace engine;

namespace {

struct Data {
    std::vector<float> l, r;
};

Data makeData(int64_t frames, bool stereo, uint32_t seed = 12345) {
    Data d;
    d.l.resize(static_cast<size_t>(frames));
    d.r.resize(static_cast<size_t>(frames));
    uint32_t s = seed;
    auto next = [&] {
        s = s * 1664525u + 1013904223u;
        return (static_cast<float>(s >> 8) / 8388608.0f) - 1.0f;
    };
    for (int64_t i = 0; i < frames; ++i) {
        d.l[i] = next();
        d.r[i] = stereo ? next() : d.l[i];
    }
    return d;
}

// Berkas sementara yang dihapus saat keluar scope.
struct TempFile {
    std::string path;
    explicit TempFile(const char* name) {
        // PID di nama supaya proses tes yang berjalan bersamaan (mis. build ASan dan TSan) tidak bertabrakan.
        path = (std::filesystem::temp_directory_path() /
                (std::string("engine_test_") + std::to_string(::getpid()) + "_" + name + ".fxpc"))
                   .string();
    }
    ~TempFile() { std::remove(path.c_str()); }
};

std::unique_ptr<ChunkedFileSource> openOrFail(const std::string& path) {
    std::string err;
    auto src = ChunkedFileSource::open(path, &err);
    if (!src) std::fprintf(stderr, "  open gagal: %s\n", err.c_str());
    return src;
}

// Membaca sampai `want` frame terkumpul (mode non-blocking: menunggu sebentar saat pembaca belum siap).
int64_t drain(AudioSource& s, std::vector<float>& l, std::vector<float>& r, int64_t want, int block) {
    std::vector<float> bl(static_cast<size_t>(block)), br(static_cast<size_t>(block));
    int64_t got = 0;
    int idle = 0;
    while (got < want && idle < 50000) {
        const int ask = static_cast<int>(std::min<int64_t>(block, want - got));
        const int n = s.read(bl.data(), br.data(), ask);
        if (n == 0) {
            if (s.eof()) break;
            ++idle;
            std::this_thread::sleep_for(std::chrono::microseconds(100));
            continue;
        }
        idle = 0;
        l.insert(l.end(), bl.begin(), bl.begin() + n);
        r.insert(r.end(), br.begin(), br.begin() + n);
        got += n;
    }
    return got;
}

bool sameSpan(const std::vector<float>& got, const std::vector<float>& want, int64_t wantStart) {
    if (got.empty()) return false;
    return std::memcmp(got.data(), want.data() + wantStart, got.size() * sizeof(float)) == 0;
}

void writeRawHeader(const std::string& path, const char* magic, uint32_t version, uint32_t channels,
                    uint32_t rate, uint64_t frames, size_t payloadFloats) {
    std::FILE* f = std::fopen(path.c_str(), "wb");
    uint64_t reserved = 0;
    std::fwrite(magic, 1, 4, f);
    std::fwrite(&version, 4, 1, f);
    std::fwrite(&channels, 4, 1, f);
    std::fwrite(&rate, 4, 1, f);
    std::fwrite(&frames, 8, 1, f);
    std::fwrite(&reserved, 8, 1, f);
    std::vector<float> payload(payloadFloats, 0.25f);
    if (!payload.empty()) std::fwrite(payload.data(), sizeof(float), payload.size(), f);
    std::fclose(f);
}

}  // namespace

TEST(reads_file_sequentially_bit_exact) {
    TempFile tf("seq");
    const auto d = makeData(100000, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), 100000));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    CHECK_EQ(src->totalFrames(), 100000);
    std::vector<float> l, r;
    CHECK_EQ(drain(*src, l, r, 100000, 480), 100000);
    CHECK(sameSpan(l, d.l, 0));
    CHECK(sameSpan(r, d.r, 0));
    CHECK(src->eof());
    CHECK_EQ(src->position(), 100000);
    float a[8], b[8];
    CHECK_EQ(src->read(a, b, 8), 0);
}

TEST(mono_file_is_upmixed) {
    TempFile tf("mono");
    const auto d = makeData(20000, false);
    CHECK(writePcmCache(tf.path, d.l.data(), nullptr, 20000));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    std::vector<float> l, r;
    CHECK_EQ(drain(*src, l, r, 20000, 512), 20000);
    CHECK(sameSpan(l, d.l, 0));
    CHECK(sameSpan(r, d.l, 0));
}

TEST(empty_file_ends_immediately) {
    TempFile tf("empty");
    CHECK(writePcmCache(tf.path, nullptr, nullptr, 0));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    CHECK(src->waitReady(2000));
    CHECK_EQ(src->totalFrames(), 0);
    CHECK(src->eof());
    float a[16], b[16];
    CHECK_EQ(src->read(a, b, 16), 0);
}

TEST(file_shorter_than_one_chunk) {
    TempFile tf("short");
    const auto d = makeData(100, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), 100));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    std::vector<float> l, r;
    CHECK_EQ(drain(*src, l, r, 500, 64), 100);
    CHECK(sameSpan(l, d.l, 0));
    CHECK(sameSpan(r, d.r, 0));
    CHECK(src->eof());
    float a[16], b[16];
    CHECK_EQ(src->read(a, b, 16), 0);
}

TEST(rejects_bad_magic_wrong_rate_and_truncated_file) {
    std::string err;
    {
        TempFile tf("badmagic");
        writeRawHeader(tf.path, "ABCD", 1, 2, 48000, 4, 8);
        CHECK(ChunkedFileSource::open(tf.path, &err) == nullptr);
        CHECK(!err.empty());
    }
    {
        TempFile tf("badrate");
        err.clear();
        writeRawHeader(tf.path, "FXPC", 1, 2, 44100, 4, 8);
        CHECK(ChunkedFileSource::open(tf.path, &err) == nullptr);
        CHECK(!err.empty());
    }
    {
        TempFile tf("badver");
        err.clear();
        writeRawHeader(tf.path, "FXPC", 2, 2, 48000, 4, 8);
        CHECK(ChunkedFileSource::open(tf.path, &err) == nullptr);
        CHECK(!err.empty());
    }
    {
        TempFile tf("badch");
        err.clear();
        writeRawHeader(tf.path, "FXPC", 1, 3, 48000, 4, 12);
        CHECK(ChunkedFileSource::open(tf.path, &err) == nullptr);
        CHECK(!err.empty());
    }
    {
        // Header menjanjikan 1000 frame stereo, isi hanya 10 float.
        TempFile tf("trunc");
        err.clear();
        writeRawHeader(tf.path, "FXPC", 1, 2, 48000, 1000, 10);
        CHECK(ChunkedFileSource::open(tf.path, &err) == nullptr);
        CHECK(!err.empty());
    }
    {
        // Lebih pendek dari header.
        TempFile tf("tiny");
        err.clear();
        std::FILE* f = std::fopen(tf.path.c_str(), "wb");
        std::fwrite("FXPC", 1, 4, f);
        std::fclose(f);
        CHECK(ChunkedFileSource::open(tf.path, &err) == nullptr);
        CHECK(!err.empty());
    }
    {
        err.clear();
        CHECK(ChunkedFileSource::open("/tidak/ada/berkas.fxpc", &err) == nullptr);
        CHECK(!err.empty());
    }
}

TEST(seek_discards_stale_chunks) {
    TempFile tf("seek");
    const auto d = makeData(200000, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), 200000));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    CHECK(src->waitReady(2000));
    std::vector<float> l, r;
    CHECK_EQ(drain(*src, l, r, 480, 480), 480);
    CHECK(sameSpan(l, d.l, 0));
    src->seek(50000);
    CHECK_EQ(src->position(), 50000);
    std::vector<float> l2, r2;
    CHECK_EQ(drain(*src, l2, r2, 5000, 480), 5000);
    CHECK(sameSpan(l2, d.l, 50000));
    CHECK(sameSpan(r2, d.r, 50000));
    // Mundur juga harus bersih dari sisa generasi sebelumnya.
    src->seek(100);
    std::vector<float> l3, r3;
    CHECK_EQ(drain(*src, l3, r3, 1000, 333), 1000);
    CHECK(sameSpan(l3, d.l, 100));
}

TEST(seek_clamps_out_of_range) {
    TempFile tf("clamp");
    const auto d = makeData(30000, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), 30000));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    src->seek(-5);
    CHECK_EQ(src->position(), 0);
    std::vector<float> l, r;
    CHECK_EQ(drain(*src, l, r, 256, 256), 256);
    CHECK(sameSpan(l, d.l, 0));
    src->seek(1000000000000LL);
    CHECK_EQ(src->position(), 30000);
    CHECK(src->eof());
    float a[16], b[16];
    CHECK_EQ(src->read(a, b, 16), 0);
}

TEST(loop_wraps_seamlessly) {
    TempFile tf("loop");
    const auto d = makeData(30000, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), 30000));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    src->setLoop(1000, 5000);
    src->seek(1000);
    std::vector<float> l, r;
    CHECK_EQ(drain(*src, l, r, 20000, 480), 20000);
    bool ok = l.size() == 20000;
    for (size_t i = 0; ok && i < l.size(); ++i) {
        const size_t idx = 1000 + (i % 4000);
        if (l[i] != d.l[idx] || r[i] != d.r[idx]) ok = false;
    }
    CHECK(ok);
    CHECK(!src->eof());
    // Loop dimatikan: lanjut dari posisi sekarang sampai akhir berkas.
    src->clearLoop();
    std::vector<float> l2, r2;
    drain(*src, l2, r2, 100000, 480);
    CHECK(src->eof());
}

TEST(invalid_loop_is_rejected) {
    TempFile tf("badloop");
    const auto d = makeData(20000, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), 20000));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    src->setLoop(5, 5);
    src->setLoop(10, 3);
    src->setLoop(-1, 10);
    src->setLoop(0, 20001);
    std::vector<float> l, r;
    CHECK_EQ(drain(*src, l, r, 40000, 480), 20000);
    CHECK(sameSpan(l, d.l, 0));
    CHECK(sameSpan(r, d.r, 0));
    CHECK(src->eof());
}

TEST(blocking_read_delivers_all_frames) {
    TempFile tf("blocking");
    const int64_t total = 200000;  // lebih besar dari ring 16 chunk, jadi pembaca harus mengisi ulang
    const auto d = makeData(total, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), total));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    src->testSetReaderDelayMicros(3000);
    src->setBlocking(true);
    std::vector<float> l, r;
    std::vector<float> bl(1000), br(1000);
    bool partial = false;
    while (static_cast<int64_t>(l.size()) < total) {
        const int64_t left = total - static_cast<int64_t>(l.size());
        const int ask = static_cast<int>(std::min<int64_t>(1000, left));
        const int n = src->read(bl.data(), br.data(), ask);
        if (n != ask) {
            partial = true;
            break;
        }
        l.insert(l.end(), bl.begin(), bl.begin() + n);
        r.insert(r.end(), br.begin(), br.begin() + n);
    }
    CHECK(!partial);
    CHECK_EQ(static_cast<int64_t>(l.size()), total);
    CHECK(sameSpan(l, d.l, 0));
    CHECK(sameSpan(r, d.r, 0));
    CHECK(src->eof());
}

TEST(underrun_returns_partial_without_blocking) {
    TempFile tf("underrun");
    const int64_t total = 400000;
    const auto d = makeData(total, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), total));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    // Tunggu ring penuh (16 chunk), lalu hentikan pembaca.
    for (int i = 0; i < 5000 && src->testChunksProduced() < 16; ++i)
        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    CHECK(src->testChunksProduced() >= 16);
    src->testPauseReader(true);
    std::this_thread::sleep_for(std::chrono::milliseconds(20));
    std::vector<float> l(140000), r(140000);
    const auto t0 = std::chrono::steady_clock::now();
    const int n = src->read(l.data(), r.data(), 140000);
    const auto ms =
        std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
    CHECK_EQ(n, 16 * ChunkedFileSource::kChunkFrames);
    CHECK(ms < 1000);
    CHECK(std::memcmp(l.data(), d.l.data(), static_cast<size_t>(n) * sizeof(float)) == 0);
    // Pembaca jalan lagi: sisa data tetap utuh dan berurutan.
    src->testPauseReader(false);
    std::vector<float> l2, r2;
    CHECK_EQ(drain(*src, l2, r2, 10000, 480), 10000);
    CHECK(sameSpan(l2, d.l, n));
}

// Sumber berantai harus berperilaku sama dengan MemorySource: seek melewati akhir loop langsung melompat ke awal loop.
TEST(seek_beyond_loop_end_matches_memory_source) {
    TempFile tf("seekloop");
    const int64_t total = 60000;
    const auto d = makeData(total, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), total));
    auto file = openOrFail(tf.path);
    CHECK(file != nullptr);
    if (!file) return;
    MemorySource mem(d.l, d.r);
    file->setBlocking(true);
    file->setLoop(1000, 30000);
    mem.setLoop(1000, 30000);
    file->seek(40000);
    mem.seek(40000);
    std::vector<float> fl(480), fr(480), ml(480), mr(480);
    bool dataOk = true;
    bool positionOk = true;
    for (int block = 0; block < 170; ++block) {
        file->read(fl.data(), fr.data(), 480);
        mem.read(ml.data(), mr.data(), 480);
        if (std::memcmp(fl.data(), ml.data(), 480 * sizeof(float)) != 0) dataOk = false;
        if (file->position() != mem.position()) positionOk = false;
    }
    CHECK(dataOk);
    CHECK(positionOk);
}

TEST(set_loop_with_position_past_end_resumes_at_loop_start) {
    TempFile tf("looppast");
    const auto d = makeData(30000, true);
    CHECK(writePcmCache(tf.path, d.l.data(), d.r.data(), 30000));
    auto src = openOrFail(tf.path);
    CHECK(src != nullptr);
    if (!src) return;
    src->setBlocking(true);
    src->seek(7000);
    src->setLoop(1000, 5000);
    CHECK_EQ(src->position(), 1000);  // posisi mencerminkan titik pemutaran akan melanjutkan
    std::vector<float> l(256), r(256);
    CHECK_EQ(src->read(l.data(), r.data(), 256), 256);
    CHECK(std::memcmp(l.data(), d.l.data() + 1000, 256 * sizeof(float)) == 0);
    CHECK_EQ(src->position(), 1256);
}
