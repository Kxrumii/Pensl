// Tes node DSP hasil port dari :dsp (paritas terhadap vektor emas dan perilaku real-time). Vektor emas dibuat
// GoldenVectorsTest dari implementasi Kotlin v1; lihat tests/golden/. Task berikutnya menambah node di berkas ini.
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <limits>
#include <memory>
#include <vector>

#include "../core/constants.h"
#include "../core/denormal.h"
#include "../graph/node.h"
#include "../graph/node_registry.h"
#include "../graph/node_types.h"
#include "golden_test_util.h"
#include "test_harness.h"

using namespace engine;

namespace {

// Toleransi paritas mutlak terhadap vektor emas: 10x selisih terukur (HPF 6,0e-8, EQ3 1,2e-7), batas atas rencana 1e-4.
constexpr float kHpfTol = 1e-6f;
constexpr float kEq3Tol = 2e-6f;
constexpr float kExpanderTol = 1e-6f;  // selisih terukur 0 (identik setelah pembulatan ke float)
constexpr float kDeEsserTol = 1e-6f;  // selisih terukur 6,0e-8 (1 ulp float)
constexpr float kCompressorTol = 1e-6f;  // selisih terukur 0 (identik setelah pembulatan ke float)
constexpr float kLimiterTol = 1e-6f;  // selisih terukur 0 (identik setelah pembulatan ke float)

struct Stereo {
    std::vector<float> l, r;
    explicit Stereo(size_t n = 0) : l(n, 0.0f), r(n, 0.0f) {}
};

Stereo dualMono(const std::vector<float>& m) {
    Stereo s(m.size());
    s.l = m;
    s.r = m;
    return s;
}

std::unique_ptr<Node> makeNode(int type) {
    auto n = createNode(type);
    n->prepare();
    n->reset();
    return n;
}

// Proses satu masukan dalam potongan `block` frame. `perBlock` (opsional) dipanggil sebelum tiap blok.
template <typename F>
Stereo runBlocks(Node& node, const Stereo& in, int block, F perBlock) {
    Stereo out(in.l.size());
    int idx = 0;
    for (size_t pos = 0; pos < in.l.size(); pos += block, ++idx) {
        const int n = static_cast<int>(std::min<size_t>(block, in.l.size() - pos));
        perBlock(idx);
        StereoIn si{in.l.data() + pos, in.r.data() + pos};
        StereoOut so{out.l.data() + pos, out.r.data() + pos};
        node.process(&si, 1, so, n);
    }
    return out;
}

Stereo run(Node& node, const Stereo& in, int block) {
    return runBlocks(node, in, block, [](int) {});
}

bool allFinite(const Stereo& s) {
    for (size_t i = 0; i < s.l.size(); ++i)
        if (!std::isfinite(s.l[i]) || !std::isfinite(s.r[i])) return false;
    return true;
}

bool bitEqual(const std::vector<float>& a, const std::vector<float>& b) {
    return a.size() == b.size() && std::memcmp(a.data(), b.data(), a.size() * sizeof(float)) == 0;
}

// Selisih terbesar antara dua kanal keluaran dan vektor emas; dicetak supaya toleransi bisa diukur.
float diffToGolden(const Stereo& out, const char* name) {
    const std::vector<float> g = golden::loadGolden(name);
    const float d = std::max(golden::maxAbsDiff(out.l, g), golden::maxAbsDiff(out.r, g));
    std::printf("    selisih maksimum vs %s: %.3e\n", name, static_cast<double>(d));
    return d;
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

Stereo sine(size_t n, double hz, double amp) {
    Stereo s(n);
    for (size_t i = 0; i < n; ++i)
        s.l[i] = s.r[i] = static_cast<float>(amp * std::sin(2.0 * 3.14159265358979323846 * hz * static_cast<double>(i) / kSampleRate));
    return s;
}

// Setiap parameter diberi nilai ekstrem (NaN, tak hingga, 0, sangat besar) di tengah pemrosesan: keluaran harus finite.
void checkExtremeParamsFinite(int type) {
    const NodeInfo* info = nodeInfo(type);
    CHECK(info != nullptr);
    if (info == nullptr) return;
    const float inf = std::numeric_limits<float>::infinity();
    const float nan = std::numeric_limits<float>::quiet_NaN();
    const float values[] = {nan, inf, -inf, 0.0f, 1e30f, -1e30f, 1e-30f};
    for (int p = 0; p < info->paramCount; ++p) {
        for (float v : values) {
            auto node = makeNode(type);
            const Stereo in = noise(4096, 7u + static_cast<uint32_t>(p), 0.7f);
            const Stereo out = runBlocks(*node, in, 512, [&](int blk) {
                if (blk == 2) node->setParam(p, v);
            });
            CHECK(allFinite(out));
            // Tanpa ramp juga aman: reset memasang target langsung.
            node->setParam(p, v);
            node->reset();
            CHECK(allFinite(run(*node, in, 300)));
        }
    }
}

}  // namespace

TEST(registry_has_new_types) {
    const NodeInfo* hpf = nodeInfo(kHpf);
    const NodeInfo* eq3 = nodeInfo(kEq3);
    CHECK(hpf != nullptr);
    CHECK(eq3 != nullptr);
    if (hpf) {
        CHECK_EQ(hpf->paramCount, 1);
        CHECK_EQ(hpf->maxInputs, 1);
        CHECK_NEAR(hpf->defaults[0], 85.0, 0.0);
        CHECK_NEAR(hpf->mins[0], 20.0, 0.0);
        CHECK_NEAR(hpf->maxs[0], 400.0, 0.0);
    }
    if (eq3) {
        CHECK_EQ(eq3->paramCount, 7);
        CHECK_EQ(eq3->maxInputs, 1);
        const float d[] = {150, 0, 320, 0, 1.2f, 6000, 0};
        const float lo[] = {40, -18, 100, -18, 0.2f, 1000, -18};
        const float hi[] = {1000, 18, 8000, 18, 8, 16000, 18};
        for (int i = 0; i < 7 && eq3->paramCount == 7; ++i) {
            CHECK_NEAR(eq3->defaults[i], d[i], 0.0);
            CHECK_NEAR(eq3->mins[i], lo[i], 0.0);
            CHECK_NEAR(eq3->maxs[i], hi[i], 0.0);
        }
    }
    CHECK(createNode(kHpf) != nullptr);
    CHECK(createNode(kEq3) != nullptr);
}

TEST(hpf_matches_golden) {
    const Stereo in = dualMono(golden::loadGolden("speech_in"));
    for (int block : {128, 1000}) {
        auto n = makeNode(kHpf);  // bawaan 85 Hz
        const Stereo out = run(*n, in, block);
        CHECK(allFinite(out));
        CHECK(diffToGolden(out, "hpf_out") <= kHpfTol);
    }
}

TEST(eq3_matches_golden) {
    const Stereo in = dualMono(golden::loadGolden("speech_in"));
    for (int block : {128, 1000}) {
        auto n = makeNode(kEq3);
        // PODCAST_WARM: low shelf 160 Hz +3 dB, peaking 400 Hz -2,5 dB Q 1,4, high shelf 5500 Hz +1,5 dB.
        const float p[] = {160.0f, 3.0f, 400.0f, -2.5f, 1.4f, 5500.0f, 1.5f};
        for (int i = 0; i < 7; ++i) n->setParam(i, p[i]);
        n->reset();  // target langsung, tanpa ramp
        const Stereo out = run(*n, in, block);
        CHECK(allFinite(out));
        CHECK(diffToGolden(out, "eq3_out") <= kEq3Tol);
    }
}

TEST(hpf_block_size_independent) {
    const Stereo in = noise(20000, 3);
    // Tanpa perubahan parameter.
    {
        auto a = makeNode(kHpf);
        auto b = makeNode(kHpf);
        const Stereo oa = run(*a, in, 64);
        const Stereo ob = run(*b, in, 1024);
        CHECK(bitEqual(oa.l, ob.l));
        CHECK(bitEqual(oa.r, ob.r));
    }
    // Parameter berubah di sampel 8192 (batas blok pada kedua ukuran), jadi jalur ramp (koefisien dihitung ulang
    // tiap 32 sampel) ikut diuji: hasilnya tetap tidak bergantung pada ukuran blok.
    {
        auto a = makeNode(kHpf);
        auto b = makeNode(kHpf);
        const Stereo oa = runBlocks(*a, in, 64, [&](int blk) { if (blk * 64 == 8192) a->setParam(0, 300.0f); });
        const Stereo ob = runBlocks(*b, in, 1024, [&](int blk) { if (blk * 1024 == 8192) b->setParam(0, 300.0f); });
        CHECK(bitEqual(oa.l, ob.l));
        CHECK(bitEqual(oa.r, ob.r));
    }
}

TEST(eq3_block_size_independent) {
    const Stereo in = noise(20000, 4);
    auto a = makeNode(kEq3);
    auto b = makeNode(kEq3);
    auto setup = [](Node& n) {
        n.setParam(1, 6.0f);
        n.setParam(3, -4.0f);
    };
    const Stereo oa = runBlocks(*a, in, 64, [&](int blk) { if (blk * 64 == 8192) setup(*a); });
    const Stereo ob = runBlocks(*b, in, 1024, [&](int blk) { if (blk * 1024 == 8192) setup(*b); });
    CHECK(bitEqual(oa.l, ob.l));
    CHECK(bitEqual(oa.r, ob.r));
}

TEST(hpf_param_sweep_is_finite_and_continuous) {
    // Review Focus 4: cutoff digeser tiap blok tanpa NaN dan tanpa lonjakan sampel ke sampel.
    const int block = 128;
    const int blocks = 200;
    const Stereo in = sine(static_cast<size_t>(block) * blocks, 150.0, 0.5);
    auto n = makeNode(kHpf);
    const Stereo out = runBlocks(*n, in, block, [&](int blk) {
        n->setParam(0, 20.0f + 380.0f * static_cast<float>(blk) / (blocks - 1));
    });
    CHECK(allFinite(out));
    float maxStep = 0.0f;
    for (size_t i = 1; i < out.l.size(); ++i) maxStep = std::max(maxStep, std::fabs(out.l[i] - out.l[i - 1]));
    std::printf("    lonjakan terbesar HPF: %.4f\n", static_cast<double>(maxStep));
    CHECK(maxStep <= 0.05f);
}

TEST(eq3_param_sweep_is_finite_and_continuous) {
    const int block = 128;
    const int blocks = 200;
    const Stereo in = sine(static_cast<size_t>(block) * blocks, 150.0, 0.5);
    auto n = makeNode(kEq3);
    const Stereo out = runBlocks(*n, in, block, [&](int blk) {
        const float t = static_cast<float>(blk) / (blocks - 1);
        n->setParam(1, 6.0f * t);             // lowGainDb 0 -> 6
        n->setParam(2, 200.0f + 1800.0f * t); // midFreq 200 -> 2000
        n->setParam(3, -6.0f + 12.0f * t);    // midGainDb -6 -> 6
    });
    CHECK(allFinite(out));
    float maxStep = 0.0f;
    for (size_t i = 1; i < out.l.size(); ++i) maxStep = std::max(maxStep, std::fabs(out.l[i] - out.l[i - 1]));
    std::printf("    lonjakan terbesar EQ3: %.4f\n", static_cast<double>(maxStep));
    CHECK(maxStep <= 0.05f);
}

TEST(hpf_eq3_nan_and_extreme_params) {
    checkExtremeParamsFinite(kHpf);
    checkExtremeParamsFinite(kEq3);
}

TEST(hpf_eq3_silence_and_short_inputs) {
    // Review Focus 2: senyap, 0 sampai beberapa frame; keluaran sepanjang masukan dan tanpa denormal.
    for (int type : {kHpf, kEq3}) {
        for (size_t frames : {static_cast<size_t>(1), static_cast<size_t>(5), static_cast<size_t>(100)}) {
            auto n = makeNode(type);
            const Stereo out = run(*n, noise(frames, 11), 64);
            CHECK_EQ(out.l.size(), frames);
            CHECK(allFinite(out));
        }
        auto n = makeNode(type);
        const Stereo out = run(*n, Stereo(48000), 480);
        for (size_t i = 0; i < out.l.size(); ++i) {
            CHECK(std::fpclassify(out.l[i]) != FP_SUBNORMAL);
            CHECK(out.l[i] == 0.0f && out.r[i] == 0.0f);
        }
    }
}

TEST(hpf_removes_dc_and_passes_high) {
    auto n = makeNode(kHpf);
    Stereo dc(48000);
    std::fill(dc.l.begin(), dc.l.end(), 0.5f);
    dc.r = dc.l;
    const Stereo out = run(*n, dc, 480);
    CHECK(std::fabs(out.l.back()) < 1e-3f);  // DC hilang setelah 1 detik
    auto m = makeNode(kHpf);
    const Stereo hi = sine(48000, 2000.0, 0.5);
    const Stereo ho = run(*m, hi, 480);
    float peak = 0.0f;
    for (size_t i = 24000; i < ho.l.size(); ++i) peak = std::max(peak, std::fabs(ho.l[i]));
    CHECK_NEAR(peak, 0.5, 0.01);  // 2 kHz lolos
}

// ---- Expander ----

TEST(expander_registry_entry) {
    const NodeInfo* e = nodeInfo(kExpander);
    CHECK(e != nullptr);
    if (e && e->paramCount == 6) {
        const float d[] = {-44, 2.2f, 14, 6, 5, 140};
        const float lo[] = {-80, 1, 0, 0, 0.1f, 5};
        const float hi[] = {0, 10, 40, 24, 100, 2000};
        for (int i = 0; i < 6; ++i) {
            CHECK_NEAR(e->defaults[i], d[i], 0.0);
            CHECK_NEAR(e->mins[i], lo[i], 0.0);
            CHECK_NEAR(e->maxs[i], hi[i], 0.0);
        }
    } else {
        CHECK(false);
    }
}

void configureNaturalCleanExpander(Node& n) {
    // NATURAL_CLEAN: -46 dB, rasio 2,0, rentang 12 dB; knee, attack, release memakai nilai bawaan v1.
    n.setParam(0, -46.0f);
    n.setParam(1, 2.0f);
    n.setParam(2, 12.0f);
    n.reset();
}

TEST(expander_matches_golden) {
    const Stereo in = dualMono(golden::loadGolden("speech_in"));
    for (int block : {128, 1000}) {
        auto n = makeNode(kExpander);
        configureNaturalCleanExpander(*n);
        const Stereo out = run(*n, in, block);
        CHECK(allFinite(out));
        CHECK(bitEqual(out.l, out.r));  // masukan dual-mono: kedua kanal identik
        CHECK(diffToGolden(out, "expander_out") <= kExpanderTol);
    }
}

TEST(expander_block_size_independent) {
    const Stereo in = noise(20000, 21, 0.01f);
    auto a = makeNode(kExpander);
    auto b = makeNode(kExpander);
    const Stereo oa = runBlocks(*a, in, 64, [&](int blk) { if (blk * 64 == 8192) a->setParam(0, -30.0f); });
    const Stereo ob = runBlocks(*b, in, 1024, [&](int blk) { if (blk * 1024 == 8192) b->setParam(0, -30.0f); });
    CHECK(bitEqual(oa.l, ob.l));
    CHECK(bitEqual(oa.r, ob.r));
}

TEST(expander_silence_and_dc) {
    // Review Focus 2 dan 3: senyap dan offset DC tetap finite, tanpa denormal, panjang keluaran = masukan.
    auto n = makeNode(kExpander);
    const Stereo silent = run(*n, Stereo(48000), 480);
    for (size_t i = 0; i < silent.l.size(); ++i) CHECK(silent.l[i] == 0.0f && silent.r[i] == 0.0f);
    auto m = makeNode(kExpander);
    Stereo dc(5 * 48000);  // 5 detik: cukup lama untuk meluruhkan gain reduction sampai ke wilayah denormal
    std::fill(dc.l.begin(), dc.l.end(), 0.1f);
    dc.r = dc.l;
    const Stereo out = run(*m, dc, 480);
    CHECK_EQ(out.l.size(), dc.l.size());
    for (size_t i = 0; i < out.l.size(); ++i) {
        CHECK(std::isfinite(out.l[i]) && std::isfinite(out.r[i]));
        CHECK(std::fpclassify(out.l[i]) != FP_SUBNORMAL);
    }
    CHECK_NEAR(out.l.back(), 0.1, 1e-6);  // DC -20 dBFS di atas ambang: gate terbuka penuh
}

TEST(expander_hard_knee_static_curve) {
    // Cabang knee <= 0 (tanpa lengkung): DC -50 dBFS, 6 dB di bawah ambang -44, rasio 2,2 -> reduksi 6 * (1 - 1/2,2).
    auto n = makeNode(kExpander);
    n->setParam(3, 0.0f);  // kneeDb
    n->reset();
    Stereo dc(48000);
    const float level = std::pow(10.0f, -50.0f / 20.0f);
    std::fill(dc.l.begin(), dc.l.end(), level);
    dc.r = dc.l;
    const Stereo out = run(*n, dc, 480);
    const double reductionDb = 6.0 * (1.0 - 1.0 / 2.2);
    const double expected = static_cast<double>(level) * std::pow(10.0, -reductionDb / 20.0);
    std::printf("    Expander knee 0: keluaran %.6e, harapan %.6e\n", static_cast<double>(out.l.back()), expected);
    CHECK_NEAR(out.l.back(), expected, expected * 1e-3);
}

TEST(expander_stereo_linked) {
    // Review Focus 5: gain sama di kedua kanal, jadi rasio R/L terjaga dan gate benar-benar bekerja.
    const size_t n = 24000;
    Stereo in = sine(n, 150.0, 0.001);  // -60 dBFS: di bawah ambang -44, gate menutup
    for (size_t i = 0; i < n; ++i) in.r[i] = in.l[i] * 0.01f;
    auto node = makeNode(kExpander);
    const Stereo out = run(*node, in, 256);
    float peakIn = 0.0f, peakOut = 0.0f;
    for (size_t i = 0; i < n; ++i) {
        CHECK_NEAR(out.r[i], 0.01 * out.l[i], 1e-6);
        if (i > n / 2) {
            peakIn = std::max(peakIn, std::fabs(in.l[i]));
            peakOut = std::max(peakOut, std::fabs(out.l[i]));
        }
    }
    std::printf("    rasio puncak keluaran/masukan Expander -60 dBFS: %.3f\n", static_cast<double>(peakOut / peakIn));
    CHECK(peakOut < peakIn * 0.6f);  // reduksi nyata: rasio 2,2 di 16 dB di bawah ambang (maksimum 14 dB)
    // Kanal kiri senyap, kanan keras: kanan menentukan gain untuk kedua kanal.
    Stereo in2(n);
    in2.r = sine(n, 150.0, 0.5).l;
    auto node2 = makeNode(kExpander);
    const Stereo out2 = run(*node2, in2, 256);
    for (size_t i = 0; i < n; ++i) CHECK(out2.l[i] == 0.0f);
    CHECK_NEAR(out2.r[n - 1], in2.r[n - 1], 1e-4);  // gate terbuka karena kanal kanan keras
}

TEST(expander_params_sanitized) {
    checkExtremeParamsFinite(kExpander);
    auto n = makeNode(kExpander);
    n->setParam(1, 0.0f);    // rasio 0 -> dijepit ke 1 (tanpa ekspansi)
    n->setParam(3, -5.0f);   // knee negatif -> 0
    n->setParam(4, 0.0f);    // attack 0 -> dijepit ke minimum
    n->reset();
    const Stereo out = run(*n, noise(4800, 5, 0.001f), 128);
    CHECK(allFinite(out));
}

TEST(expander_threshold_sweep_is_continuous) {
    // Review Focus 4: ambang digeser dari -80 ke 0 dB tiap blok; gain berubah halus, tanpa klik.
    const int block = 128;
    const int blocks = 200;
    const Stereo in = sine(static_cast<size_t>(block) * blocks, 150.0, 0.2);
    auto n = makeNode(kExpander);
    const Stereo out = runBlocks(*n, in, block, [&](int blk) {
        n->setParam(0, -80.0f + 80.0f * static_cast<float>(blk) / (blocks - 1));
    });
    CHECK(allFinite(out));
    float maxStep = 0.0f;
    for (size_t i = 1; i < out.l.size(); ++i) maxStep = std::max(maxStep, std::fabs(out.l[i] - out.l[i - 1]));
    std::printf("    lonjakan terbesar Expander: %.4f\n", static_cast<double>(maxStep));
    CHECK(maxStep <= 0.02f);  // sinus 0,2 @150 Hz punya langkah maksimum 0,0039; klik akan jauh di atas ini
}

// ---- De-esser ----

// Besar komponen pada frekuensi `hz` (Goertzel) untuk sampel [from, to).
double toneMagnitude(const std::vector<float>& x, size_t from, size_t to, double hz) {
    const double w = 2.0 * 3.14159265358979323846 * hz / kSampleRate;
    const double coeff = 2.0 * std::cos(w);
    double s1 = 0.0, s2 = 0.0;
    for (size_t i = from; i < to; ++i) {
        const double s = x[i] + coeff * s1 - s2;
        s2 = s1;
        s1 = s;
    }
    const double power = s1 * s1 + s2 * s2 - coeff * s1 * s2;
    return std::sqrt(std::max(power, 0.0)) * 2.0 / static_cast<double>(to - from);
}

// 200 Hz kontinu ditambah semburan 6,5 kHz antara 0,25 s dan 0,75 s dari 1 detik.
Stereo voiceWithSibilance(double sibAmp) {
    Stereo s(kSampleRate);
    for (size_t i = 0; i < s.l.size(); ++i) {
        const double t = static_cast<double>(i) / kSampleRate;
        double v = 0.3 * std::sin(2.0 * 3.14159265358979323846 * 200.0 * t);
        if (i >= kSampleRate / 4 && i < 3 * kSampleRate / 4) v += sibAmp * std::sin(2.0 * 3.14159265358979323846 * 6500.0 * t);
        s.l[i] = s.r[i] = static_cast<float>(v);
    }
    return s;
}

TEST(deesser_registry_entry) {
    const NodeInfo* e = nodeInfo(kDeEsser);
    CHECK(e != nullptr);
    if (e && e->paramCount == 6) {
        const float d[] = {6500, 1.6f, -22, 6, 2, 45};
        const float lo[] = {2000, 0.3f, -60, 0, 0.1f, 5};
        const float hi[] = {12000, 8, 0, 24, 50, 500};
        for (int i = 0; i < 6; ++i) {
            CHECK_NEAR(e->defaults[i], d[i], 0.0);
            CHECK_NEAR(e->mins[i], lo[i], 0.0);
            CHECK_NEAR(e->maxs[i], hi[i], 0.0);
        }
    } else {
        CHECK(false);
    }
}

TEST(deesser_matches_golden) {
    const Stereo in = dualMono(golden::loadGolden("speech_in"));
    for (int block : {128, 1000}) {
        auto n = makeNode(kDeEsser);
        // VOICEOVER_CRISP: 6800 Hz, -23 dB, reduksi maksimum 7 dB; Q, attack, release = bawaan v1.
        n->setParam(0, 6800.0f);
        n->setParam(2, -23.0f);
        n->setParam(3, 7.0f);
        n->reset();
        const Stereo out = run(*n, in, block);
        CHECK(allFinite(out));
        CHECK(bitEqual(out.l, out.r));
        CHECK(diffToGolden(out, "deesser_out") <= kDeEsserTol);
    }
}

TEST(deesser_block_size_independent) {
    const Stereo in = voiceWithSibilance(0.3);
    auto a = makeNode(kDeEsser);
    auto b = makeNode(kDeEsser);
    const Stereo oa = runBlocks(*a, in, 64, [&](int blk) { if (blk * 64 == 8192) a->setParam(0, 5000.0f); });
    const Stereo ob = runBlocks(*b, in, 1024, [&](int blk) { if (blk * 1024 == 8192) b->setParam(0, 5000.0f); });
    CHECK(bitEqual(oa.l, ob.l));
    CHECK(bitEqual(oa.r, ob.r));
}

TEST(deesser_reduces_sibilance_not_low) {
    const Stereo in = voiceWithSibilance(0.3);
    auto n = makeNode(kDeEsser);
    const Stereo out = run(*n, in, 256);
    // Jendela mantap di dalam semburan: 0,5 s sampai 0,7 s (attack 2 ms sudah lama selesai).
    const size_t from = kSampleRate / 2, to = 7 * kSampleRate / 10;
    const double low0 = toneMagnitude(in.l, from, to, 200.0), low1 = toneMagnitude(out.l, from, to, 200.0);
    const double hi0 = toneMagnitude(in.l, from, to, 6500.0), hi1 = toneMagnitude(out.l, from, to, 6500.0);
    const double lowChangeDb = 20.0 * std::log10(low1 / low0);
    const double hiChangeDb = 20.0 * std::log10(hi1 / hi0);
    std::printf("    perubahan 200 Hz: %.4f dB, perubahan 6,5 kHz: %.3f dB\n", lowChangeDb, hiChangeDb);
    CHECK(std::fabs(lowChangeDb) < 0.1);
    CHECK(hiChangeDb <= -3.0);
    // Di luar semburan sinyal lewat tanpa reduksi.
    const double pre0 = toneMagnitude(in.l, 0, kSampleRate / 5, 200.0), pre1 = toneMagnitude(out.l, 0, kSampleRate / 5, 200.0);
    CHECK_NEAR(pre1 / pre0, 1.0, 1e-3);
}

TEST(deesser_stereo_linked_and_extreme_params) {
    // Review Focus 5: kanal kanan 40 dB lebih pelan, tapi gain mengikuti kanal kiri yang keras.
    Stereo in = voiceWithSibilance(0.3);
    for (size_t i = 0; i < in.r.size(); ++i) in.r[i] = in.l[i] * 0.01f;
    auto n = makeNode(kDeEsser);
    const Stereo out = run(*n, in, 256);
    const size_t from = kSampleRate / 2, to = 7 * kSampleRate / 10;
    const double ratioL = toneMagnitude(out.l, from, to, 6500.0) / toneMagnitude(in.l, from, to, 6500.0);
    const double ratioR = toneMagnitude(out.r, from, to, 6500.0) / toneMagnitude(in.r, from, to, 6500.0);
    CHECK(ratioL < 0.75);                 // reduksi nyata
    CHECK_NEAR(ratioL, ratioR, 0.01);     // sama di kedua kanal
    // Review Focus 1.
    checkExtremeParamsFinite(kDeEsser);
}

TEST(deesser_silence_and_short) {
    for (size_t frames : {static_cast<size_t>(1), static_cast<size_t>(7), static_cast<size_t>(100)}) {
        auto n = makeNode(kDeEsser);
        const Stereo out = run(*n, noise(frames, 31), 64);
        CHECK_EQ(out.l.size(), frames);
        CHECK(allFinite(out));
    }
    auto n = makeNode(kDeEsser);
    const Stereo out = run(*n, Stereo(48000), 480);
    for (size_t i = 0; i < out.l.size(); ++i) CHECK(out.l[i] == 0.0f && out.r[i] == 0.0f);
}

TEST(deesser_param_sweep_is_continuous) {
    // Review Focus 4: frekuensi tengah dan ambang digeser tiap blok; tanpa NaN dan tanpa klik.
    const int block = 128;
    const int blocks = 200;
    Stereo in = sine(static_cast<size_t>(block) * blocks, 150.0, 0.2);
    const Stereo hf = sine(in.l.size(), 6500.0, 0.02);
    for (size_t i = 0; i < in.l.size(); ++i) in.l[i] = in.r[i] = in.l[i] + hf.l[i];
    auto n = makeNode(kDeEsser);
    const Stereo out = runBlocks(*n, in, block, [&](int blk) {
        const float t = static_cast<float>(blk) / (blocks - 1);
        n->setParam(0, 2000.0f + 10000.0f * t);
        n->setParam(2, -60.0f + 40.0f * t);
    });
    CHECK(allFinite(out));
    float maxStep = 0.0f;
    for (size_t i = 1; i < out.l.size(); ++i) maxStep = std::max(maxStep, std::fabs(out.l[i] - out.l[i - 1]));
    std::printf("    lonjakan terbesar De-esser: %.4f\n", static_cast<double>(maxStep));
    CHECK(maxStep <= 0.03f);  // langkah maksimum masukan ~0,021
}

// ---- Kompresor ----

TEST(compressor_registry_entry) {
    const NodeInfo* e = nodeInfo(kCompressor);
    CHECK(e != nullptr);
    if (e && e->paramCount == 6) {
        const float d[] = {-18, 2.2f, 6, 10, 120, 0};
        const float lo[] = {-60, 1, 0, 0.1f, 5, -12};
        const float hi[] = {0, 20, 24, 200, 2000, 24};
        for (int i = 0; i < 6; ++i) {
            CHECK_NEAR(e->defaults[i], d[i], 0.0);
            CHECK_NEAR(e->mins[i], lo[i], 0.0);
            CHECK_NEAR(e->maxs[i], hi[i], 0.0);
        }
    } else {
        CHECK(false);
    }
}

TEST(compressor_matches_golden) {
    const Stereo in = dualMono(golden::loadGolden("speech_in"));
    for (int block : {128, 1000}) {
        auto n = makeNode(kCompressor);
        // PODCAST_WARM: -20 dB, rasio 3, attack 10 ms, release 140 ms; knee 6 dB dan makeup 0 = bawaan.
        n->setParam(0, -20.0f);
        n->setParam(1, 3.0f);
        n->setParam(4, 140.0f);
        n->reset();
        const Stereo out = run(*n, in, block);
        CHECK(allFinite(out));
        CHECK(bitEqual(out.l, out.r));
        CHECK(diffToGolden(out, "compressor_out") <= kCompressorTol);
    }
}

TEST(compressor_block_size_independent) {
    const Stereo in = noise(20000, 41, 0.6f);
    auto a = makeNode(kCompressor);
    auto b = makeNode(kCompressor);
    const Stereo oa = runBlocks(*a, in, 64, [&](int blk) { if (blk * 64 == 8192) a->setParam(0, -30.0f); });
    const Stereo ob = runBlocks(*b, in, 1024, [&](int blk) { if (blk * 1024 == 8192) b->setParam(0, -30.0f); });
    CHECK(bitEqual(oa.l, ob.l));
    CHECK(bitEqual(oa.r, ob.r));
}

TEST(compressor_static_curve) {
    // Detektor v1 bekerja per sampel tanpa envelope, jadi kurva statis diukur dengan masukan konstan (DC
    // -6 dBFS): ambang -18, rasio 4, knee 0 -> reduksi tetap (12 dB overshoot) * (1 - 1/4) = 9 dB.
    auto n = makeNode(kCompressor);
    n->setParam(0, -18.0f);
    n->setParam(1, 4.0f);
    n->setParam(2, 0.0f);
    n->reset();
    Stereo dc(48000);
    std::fill(dc.l.begin(), dc.l.end(), 0.5f);
    dc.r = dc.l;
    const Stereo out = run(*n, dc, 480);
    const double grDb = -20.0 * std::log10(static_cast<double>(out.l.back()) / 0.5);
    std::printf("    reduksi statis terukur: %.4f dB (harapan 9)\n", grDb);
    CHECK_NEAR(grDb, 9.0, 0.05);
    // Sinus 1 kHz -6 dBFS: reduksi rata-rata lebih kecil dari 9 dB karena detektor per sampel, tetapi nyata.
    auto m = makeNode(kCompressor);
    m->setParam(0, -18.0f);
    m->setParam(1, 4.0f);
    m->setParam(2, 0.0f);
    m->reset();
    const Stereo tone = sine(48000, 1000.0, 0.5);
    const Stereo to = run(*m, tone, 480);
    float peak = 0.0f;
    for (size_t i = 36000; i < to.l.size(); ++i) peak = std::max(peak, std::fabs(to.l[i]));
    const double toneGrDb = -20.0 * std::log10(static_cast<double>(peak) / 0.5);
    std::printf("    reduksi sinus 1 kHz terukur: %.3f dB\n", toneGrDb);
    CHECK(toneGrDb > 3.0 && toneGrDb <= 9.2);
}

TEST(compressor_makeup_gain) {
    auto n = makeNode(kCompressor);
    n->setParam(0, 0.0f);   // ambang 0 dB: sinyal -30 dBFS di bawah ambang, tanpa reduksi
    n->setParam(5, 6.0f);   // makeup +6 dB
    n->reset();
    const Stereo in = sine(9600, 440.0, 0.03);
    const Stereo out = run(*n, in, 256);
    for (size_t i = 0; i < in.l.size(); ++i) CHECK_NEAR(out.l[i], in.l[i] * 1.9952623149688795, 1e-6);
}

TEST(compressor_silence_clipping_dc) {
    // Review Focus 2 dan 3.
    auto z = makeNode(kCompressor);
    const Stereo zero = run(*z, Stereo(48000), 480);
    for (size_t i = 0; i < zero.l.size(); ++i) CHECK(zero.l[i] == 0.0f && zero.r[i] == 0.0f);

    auto c = makeNode(kCompressor);
    const Stereo hot = sine(48000, 220.0, 2.0);  // +6 dBFS (clipping di jalur lain)
    const Stereo ho = run(*c, hot, 480);
    CHECK(allFinite(ho));
    for (size_t i = 0; i < ho.l.size(); ++i) CHECK(std::fpclassify(ho.l[i]) != FP_SUBNORMAL);

    auto d = makeNode(kCompressor);
    Stereo dc(5 * 48000);
    std::fill(dc.l.begin(), dc.l.end(), 0.05f);
    dc.r = dc.l;
    const Stereo dcOut = run(*d, dc, 480);
    CHECK(allFinite(dcOut));
    CHECK_NEAR(dcOut.l.back(), 0.05, 1e-6);  // -26 dBFS: di bawah awal knee (-21 dB), tanpa reduksi
    for (size_t i = 0; i < dcOut.l.size(); ++i) CHECK(std::fpclassify(dcOut.l[i]) != FP_SUBNORMAL);

    for (size_t frames : {static_cast<size_t>(1), static_cast<size_t>(7), static_cast<size_t>(100)}) {
        auto s = makeNode(kCompressor);
        const Stereo out = run(*s, noise(frames, 51), 64);
        CHECK_EQ(out.l.size(), frames);
        CHECK(allFinite(out));
    }
}

TEST(compressor_stereo_linked) {
    // Review Focus 5: kanan 40 dB lebih pelan memakai gain yang sama dengan kiri yang menentukan reduksi.
    const size_t n = 24000;
    Stereo in = sine(n, 200.0, 0.8);
    for (size_t i = 0; i < n; ++i) in.r[i] = in.l[i] * 0.01f;
    auto node = makeNode(kCompressor);
    const Stereo out = run(*node, in, 256);
    float peakIn = 0.0f, peakOut = 0.0f;
    for (size_t i = 0; i < n; ++i) {
        CHECK_NEAR(out.r[i], 0.01 * out.l[i], 1e-6);
        if (i > n / 2) {
            peakIn = std::max(peakIn, std::fabs(in.l[i]));
            peakOut = std::max(peakOut, std::fabs(out.l[i]));
        }
    }
    CHECK(peakOut < peakIn * 0.95f);  // reduksi nyata
}

TEST(compressor_params_sanitized) {
    checkExtremeParamsFinite(kCompressor);
    auto n = makeNode(kCompressor);
    n->setParam(1, 0.0f);   // rasio 0 -> dijepit ke 1
    n->setParam(2, -3.0f);  // knee negatif -> 0
    n->setParam(3, 0.0f);   // attack 0 -> minimum
    n->reset();
    CHECK(allFinite(run(*n, noise(4800, 6, 0.9f), 128)));
}

TEST(compressor_param_sweep_is_continuous) {
    // Review Focus 4: ambang dan makeup digeser tiap blok; gain berubah halus.
    const int block = 128;
    const int blocks = 200;
    const Stereo in = sine(static_cast<size_t>(block) * blocks, 150.0, 0.2);
    auto n = makeNode(kCompressor);
    const Stereo out = runBlocks(*n, in, block, [&](int blk) {
        const float t = static_cast<float>(blk) / (blocks - 1);
        n->setParam(0, -60.0f * (1.0f - t));
        n->setParam(5, -12.0f + 24.0f * t);
    });
    CHECK(allFinite(out));
    float maxStep = 0.0f;
    for (size_t i = 1; i < out.l.size(); ++i) maxStep = std::max(maxStep, std::fabs(out.l[i] - out.l[i - 1]));
    std::printf("    lonjakan terbesar Kompresor: %.4f\n", static_cast<double>(maxStep));
    CHECK(maxStep <= 0.04f);  // masukan 0,2 @150 Hz: langkah 0,0039; makeup sampai +12 dB (x4) -> ~0,016
}

// ---- Limiter ----

constexpr int kLimiterLookahead = 240;  // 5 ms @ 48 kHz

// Masukan diikuti `extra` frame senyap: node limiter menunda 240 frame, jadi sisa sinyal baru keluar setelah itu.
Stereo withFlush(const Stereo& in, size_t extra) {
    Stereo s = in;
    s.l.resize(in.l.size() + extra, 0.0f);
    s.r.resize(in.r.size() + extra, 0.0f);
    return s;
}

Stereo dropFirst(const Stereo& in, size_t count) {
    Stereo s;
    s.l.assign(in.l.begin() + static_cast<std::ptrdiff_t>(count), in.l.end());
    s.r.assign(in.r.begin() + static_cast<std::ptrdiff_t>(count), in.r.end());
    return s;
}

TEST(limiter_registry_entry) {
    const NodeInfo* e = nodeInfo(kLimiter);
    CHECK(e != nullptr);
    if (e && e->paramCount == 2) {
        CHECK_NEAR(e->defaults[0], -1.0, 0.0);
        CHECK_NEAR(e->mins[0], -24.0, 0.0);
        CHECK_NEAR(e->maxs[0], 0.0, 0.0);
        CHECK_NEAR(e->defaults[1], 50.0, 0.0);
        CHECK_NEAR(e->mins[1], 5.0, 0.0);
        CHECK_NEAR(e->maxs[1], 500.0, 0.0);
    } else {
        CHECK(false);
    }
    auto n = createNode(kLimiter);
    CHECK(n != nullptr);
    if (n) {
        CHECK_EQ(n->latencyFrames(), kLimiterLookahead);
        CHECK_EQ(n->tailFrames(), 0);  // latensi 240 frame sudah cukup untuk mengeluarkan sisa sinyal
    }
}

TEST(limiter_matches_golden) {
    // Masukan speech_in x4 supaya melewati ceiling -1 dBFS.
    std::vector<float> m = golden::loadGolden("speech_in");
    for (float& v : m) v *= 4.0f;
    const Stereo in = dualMono(m);
    for (int block : {128, 1000}) {
        auto n = makeNode(kLimiter);
        const Stereo raw = run(*n, withFlush(in, kLimiterLookahead), block);
        CHECK(allFinite(raw));
        // 240 frame pertama adalah latensi (senyap); setelahnya sama dengan keluaran PeakLimiter v1 tanpa penundaan.
        for (int i = 0; i < kLimiterLookahead; ++i) CHECK(raw.l[static_cast<size_t>(i)] == 0.0f);
        const Stereo out = dropFirst(raw, kLimiterLookahead);
        CHECK_EQ(out.l.size(), in.l.size());
        CHECK(bitEqual(out.l, out.r));
        CHECK(diffToGolden(out, "limiter_out") <= kLimiterTol);
    }
}

TEST(limiter_block_size_independent) {
    const Stereo in = withFlush(noise(20000, 61, 3.0f), kLimiterLookahead);
    auto a = makeNode(kLimiter);
    auto b = makeNode(kLimiter);
    const Stereo oa = runBlocks(*a, in, 64, [&](int blk) { if (blk * 64 == 8192) a->setParam(0, -6.0f); });
    const Stereo ob = runBlocks(*b, in, 1024, [&](int blk) { if (blk * 1024 == 8192) b->setParam(0, -6.0f); });
    CHECK(bitEqual(oa.l, ob.l));
    CHECK(bitEqual(oa.r, ob.r));
}

TEST(limiter_never_exceeds_ceiling) {
    // Review Focus 3: derau acak +-4, sinus yang di-clip, dan lonjakan tunggal; puncak tidak pernah melewati ceiling.
    for (float ceilingDb : {-1.0f, -6.0f, -0.1f, -24.0f, 0.0f}) {
        const double ceilingLin = std::pow(10.0, static_cast<double>(ceilingDb) / 20.0);
        Stereo hot = noise(30000, 71, 4.0f);
        const Stereo clip = sine(30000, 440.0, 2.5);
        for (size_t i = 0; i < 10000; ++i) { hot.l[i] = clip.l[i]; hot.r[i] = clip.r[i]; }
        hot.l[20000] = hot.r[20000] = 100.0f;  // lonjakan tunggal
        auto n = makeNode(kLimiter);
        n->setParam(0, ceilingDb);
        n->reset();
        const Stereo out = run(*n, withFlush(hot, kLimiterLookahead), 333);
        CHECK(allFinite(out));
        float peak = 0.0f;
        for (size_t i = 0; i < out.l.size(); ++i) peak = std::max(peak, std::max(std::fabs(out.l[i]), std::fabs(out.r[i])));
        CHECK(peak <= ceilingLin + 1e-6);
        CHECK(peak > 0.5 * ceilingLin);  // tidak terlalu agresif: sinyal tetap terdengar
    }
}

TEST(limiter_stereo_linked) {
    // Review Focus 5: kiri keras dan kanan 40 dB lebih pelan memakai gain yang sama.
    const size_t n = 24000;
    Stereo in = sine(n, 200.0, 3.0);
    for (size_t i = 0; i < n; ++i) in.r[i] = in.l[i] * 0.01f;
    auto node = makeNode(kLimiter);
    const Stereo out = run(*node, withFlush(in, kLimiterLookahead), 256);
    for (size_t i = 0; i < out.l.size(); ++i) CHECK_NEAR(out.r[i], 0.01 * out.l[i], 1e-6);
}

TEST(limiter_below_ceiling_is_transparent) {
    // Sinyal di bawah ceiling hanya tertunda 240 frame, nilainya tidak berubah.
    const Stereo in = sine(9600, 330.0, 0.3);
    auto n = makeNode(kLimiter);
    const Stereo out = dropFirst(run(*n, withFlush(in, kLimiterLookahead), 480), kLimiterLookahead);
    CHECK(bitEqual(out.l, in.l));
    CHECK(bitEqual(out.r, in.r));
}

TEST(limiter_params_sanitized_and_silence) {
    checkExtremeParamsFinite(kLimiter);
    auto n = makeNode(kLimiter);
    const Stereo out = run(*n, Stereo(48000), 480);
    for (size_t i = 0; i < out.l.size(); ++i) CHECK(out.l[i] == 0.0f && out.r[i] == 0.0f);
}

TEST(limiter_ceiling_sweep_is_continuous) {
    // Review Focus 4: ceiling digeser tiap blok; keluaran halus tanpa klik.
    const int block = 128;
    const int blocks = 200;
    const Stereo in = sine(static_cast<size_t>(block) * blocks, 150.0, 0.8);
    auto n = makeNode(kLimiter);
    const Stereo out = runBlocks(*n, in, block, [&](int blk) {
        n->setParam(0, -24.0f * (1.0f - static_cast<float>(blk) / (blocks - 1)));
    });
    CHECK(allFinite(out));
    float maxStep = 0.0f;
    for (size_t i = 1; i < out.l.size(); ++i) maxStep = std::max(maxStep, std::fabs(out.l[i] - out.l[i - 1]));
    std::printf("    lonjakan terbesar Limiter: %.4f\n", static_cast<double>(maxStep));
    CHECK(maxStep <= 0.03f);  // masukan 0,8 @150 Hz: langkah maksimum 0,0157
}

// Detektor dinamika harus memakai kedua kanal (max(|L|,|R|)). Tes ini bit-exact: kanal yang senyap tidak boleh
// mengubah gain, jadi (L=x, R=0) harus menghasilkan kiri persis sama dengan (L=x, R=x), dan (L=0, R=x) kanan
// persis sama dengan (L=x, R=x). Mutasi yang hanya membaca satu kanal atau merata-ratakan kanal akan gagal.
namespace {

void checkDetectorUsesBothChannels(int type, const Stereo& loud, size_t flush, const char* label) {
    const size_t n = loud.l.size();
    Stereo both(n), onlyL(n), onlyR(n);
    both.l = loud.l;
    both.r = loud.l;
    onlyL.l = loud.l;  // kanan senyap
    onlyR.r = loud.l;  // kiri senyap
    auto a = makeNode(type);
    auto b = makeNode(type);
    auto c = makeNode(type);
    const Stereo outBoth = run(*a, withFlush(both, flush), 256);
    const Stereo outL = run(*b, withFlush(onlyL, flush), 256);
    const Stereo outR = run(*c, withFlush(onlyR, flush), 256);
    CHECK(bitEqual(outL.l, outBoth.l));
    CHECK(bitEqual(outR.r, outBoth.r));
    // Pastikan node benar-benar bereaksi, supaya kesamaan bit bukan karena tidak ada reduksi sama sekali.
    float peakIn = 0.0f, peakOut = 0.0f;
    for (size_t i = n / 2; i < n; ++i) {
        peakIn = std::max(peakIn, std::fabs(loud.l[i]));
        peakOut = std::max(peakOut, std::fabs(outBoth.l[i + flush]));
    }
    std::printf("    %s: puncak keluaran/masukan %.3f\n", label, static_cast<double>(peakOut / peakIn));
    CHECK(peakOut < peakIn * 0.95f);
}

}  // namespace

TEST(dynamics_detector_uses_both_channels) {
    const size_t n = 24000;
    checkDetectorUsesBothChannels(kExpander, sine(n, 150.0, 0.001), 0, "expander");
    checkDetectorUsesBothChannels(kCompressor, sine(n, 200.0, 0.8), 0, "kompresor");
    checkDetectorUsesBothChannels(kLimiter, sine(n, 200.0, 3.0), kLimiterLookahead, "limiter");
    checkDetectorUsesBothChannels(kDeEsser, voiceWithSibilance(0.3), 0, "de-esser");
}
