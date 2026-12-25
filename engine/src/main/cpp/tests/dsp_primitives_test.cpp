// Tes primitif DSP: biquad (koefisien, kestabilan, bentuk DF2T), utilitas dB, dan pembaca vektor emas.
#include <cmath>
#include <fstream>
#include <limits>
#include <sstream>
#include <string>
#include <vector>

#include "../dsp/biquad.h"
#include "../dsp/db_util.h"
#include "golden_test_util.h"
#include "test_harness.h"

namespace {

using engine::BiquadCoeffs;

struct CoeffLine {
    std::string kind;
    double fs, f, gainDb, q;
    BiquadCoeffs expected;
};

// coeffs.txt: satu baris per kasus, ditulis GoldenVectorsTest dari BiquadFilter v1.
// Format: <jenis> <fs> <f> <gainDb> <q> <b0> <b1> <b2> <a1> <a2>
std::vector<CoeffLine> loadCoeffLines() {
    std::ifstream in(golden::path("coeffs.txt"));
    if (!in) {
        std::fprintf(stderr, "  coeffs.txt tidak ada (jalankan GoldenVectorsTest dengan UPDATE_GOLDEN=1)\n");
        std::abort();
    }
    std::vector<CoeffLine> out;
    std::string line;
    while (std::getline(in, line)) {
        if (line.empty() || line[0] == '#') continue;
        std::istringstream s(line);
        CoeffLine c;
        s >> c.kind >> c.fs >> c.f >> c.gainDb >> c.q >> c.expected.b0 >> c.expected.b1 >> c.expected.b2 >>
            c.expected.a1 >> c.expected.a2;
        if (s.fail()) {
            std::fprintf(stderr, "  baris coeffs.txt rusak: %s\n", line.c_str());
            std::abort();
        }
        out.push_back(c);
    }
    return out;
}

BiquadCoeffs make(const CoeffLine& c) {
    if (c.kind == "highpass") return engine::makeHighPass(c.fs, c.f, c.q);
    if (c.kind == "lowshelf") return engine::makeLowShelf(c.fs, c.f, c.gainDb, c.q);
    if (c.kind == "peaking") return engine::makePeaking(c.fs, c.f, c.gainDb, c.q);
    if (c.kind == "highshelf") return engine::makeHighShelf(c.fs, c.f, c.gainDb, c.q);
    if (c.kind == "bandpass") return engine::makeBandPass(c.fs, c.f, c.q);
    std::fprintf(stderr, "  jenis tak dikenal: %s\n", c.kind.c_str());
    std::abort();
}

bool finite(const BiquadCoeffs& c) {
    return std::isfinite(c.b0) && std::isfinite(c.b1) && std::isfinite(c.b2) && std::isfinite(c.a1) &&
           std::isfinite(c.a2);
}

// Kriteria kestabilan biquad: kedua pole di dalam lingkaran satuan.
bool stable(const BiquadCoeffs& c) { return std::fabs(c.a2) < 1.0 && std::fabs(c.a1) < 1.0 + c.a2; }

size_t checkKind(const char* kind) {
    size_t n = 0;
    for (const CoeffLine& c : loadCoeffLines()) {
        if (c.kind != kind) continue;
        ++n;
        const BiquadCoeffs m = make(c);
        CHECK_NEAR(m.b0, c.expected.b0, 1e-12);
        CHECK_NEAR(m.b1, c.expected.b1, 1e-12);
        CHECK_NEAR(m.b2, c.expected.b2, 1e-12);
        CHECK_NEAR(m.a1, c.expected.a1, 1e-12);
        CHECK_NEAR(m.a2, c.expected.a2, 1e-12);
    }
    return n;
}

}  // namespace

TEST(biquad_matches_kotlin_highpass_coefficients) { CHECK(checkKind("highpass") >= 3); }

TEST(biquad_matches_kotlin_shelf_peaking_bandpass_coefficients) {
    CHECK(checkKind("lowshelf") >= 3);
    CHECK(checkKind("peaking") >= 3);
    CHECK(checkKind("highshelf") >= 3);
    CHECK(checkKind("bandpass") >= 2);
}

TEST(biquad_clamps_extreme_inputs) {
    const double inf = std::numeric_limits<double>::infinity();
    const double nan = std::numeric_limits<double>::quiet_NaN();
    const double freqs[] = {0.0, -5.0, 1.0, 48000.0, 24000.0, 1e9, nan, inf, -inf};
    const double qs[] = {0.0, -1.0, 1e-9, 1e9, nan, inf};
    const double gains[] = {nan, 1e9, -1e9, inf, 6.0};
    const double fs = 48000.0;
    int combos = 0;
    for (double f : freqs) {
        for (double q : qs) {
            std::vector<BiquadCoeffs> all = {engine::makeHighPass(fs, f, q), engine::makeBandPass(fs, f, q)};
            for (double g : gains) {
                all.push_back(engine::makeLowShelf(fs, f, g, q));
                all.push_back(engine::makePeaking(fs, f, g, q));
                all.push_back(engine::makeHighShelf(fs, f, g, q));
            }
            for (const BiquadCoeffs& c : all) {
                ++combos;
                CHECK(finite(c));
                CHECK(stable(c));
                // Impuls: keluaran harus terbatas.
                engine::Biquad bq;
                bq.set(c);
                double peak = 0.0;
                for (int i = 0; i < 4000; ++i) {
                    const double y = bq.process(i == 0 ? 1.0 : 0.0);
                    CHECK(std::isfinite(y));
                    peak = std::fmax(peak, std::fabs(y));
                }
                CHECK(peak < 1e4);
            }
        }
    }
    CHECK_EQ(combos, 9 * 6 * 17);  // 9 frekuensi x 6 Q x (2 + 3 jenis x 5 gain)
}

TEST(shelf_zero_gain_is_bypass) {
    const BiquadCoeffs by = engine::bypassCoeffs();
    CHECK(by.b0 == 1.0 && by.b1 == 0.0 && by.b2 == 0.0 && by.a1 == 0.0 && by.a2 == 0.0);
    for (const BiquadCoeffs& c : {engine::makeLowShelf(48000, 150, 0.0, 0.7), engine::makePeaking(48000, 400, 0.0, 1.4),
                                  engine::makeHighShelf(48000, 6000, 0.0, 0.7)}) {
        CHECK(c.b0 == 1.0 && c.b1 == 0.0 && c.b2 == 0.0 && c.a1 == 0.0 && c.a2 == 0.0);
    }
}

TEST(biquad_is_direct_form_two_transposed) {
    // Rekursi langsung y[n] = b0 x[n] + b1 x[n-1] + b2 x[n-2] - a1 y[n-1] - a2 y[n-2] harus sama dengan DF2T.
    const BiquadCoeffs c = engine::makePeaking(48000, 400, -2.5, 1.4);
    engine::Biquad bq;
    bq.set(c);
    double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
    unsigned seed = 12345;
    for (int i = 0; i < 5000; ++i) {
        seed = seed * 1664525u + 1013904223u;
        const double x = (static_cast<double>(seed >> 8) / 8388608.0) - 1.0;
        const double y = c.b0 * x + c.b1 * x1 + c.b2 * x2 - c.a1 * y1 - c.a2 * y2;
        CHECK_NEAR(bq.process(x), y, 1e-10);
        x2 = x1; x1 = x; y2 = y1; y1 = y;
    }
    bq.reset();
    CHECK_NEAR(bq.process(1.0), c.b0, 1e-15);  // keadaan nol setelah reset
}

TEST(db_util_values) {
    CHECK_NEAR(engine::toDb(1.0), 0.0, 1e-12);
    CHECK_NEAR(engine::toDb(0.5), -6.020599913279624, 1e-9);
    CHECK_NEAR(engine::toDb(-0.5), -6.020599913279624, 1e-9);  // memakai |x|
    CHECK_NEAR(engine::toDb(0.0), -180.0, 1e-9);               // lantai 1e-9
    CHECK_NEAR(engine::fromDb(-6.020599913279624), 0.5, 1e-12);
    CHECK_NEAR(engine::fromDb(engine::toDb(0.123)), 0.123, 1e-12);
}

TEST(golden_speech_in_loads) {
    const std::vector<float> in = golden::loadGolden("speech_in");
    CHECK_EQ(in.size(), static_cast<size_t>(36000));
    float peak = 0.0f;
    for (float v : in) {
        CHECK(std::isfinite(v));
        peak = std::fmax(peak, std::fabs(v));
    }
    CHECK(peak > 0.1f && peak <= 1.0f);
    CHECK(golden::maxAbsDiff(in, in) == 0.0f);
    CHECK(golden::maxAbsDiff(in, std::vector<float>(10)) == INFINITY);
}
