// Blok DSP efek kreatif: LFO, delay fraksional, filter TPT, dan ducking.
#include <cmath>
#include <cstdint>

#include "../dsp/duck.h"
#include "../dsp/frac_delay.h"
#include "../dsp/lfo.h"
#include "../dsp/svf.h"
#include "test_harness.h"

using namespace engine;

TEST(lfo_period_matches_rate) {
    Lfo lfo;
    lfo.setRate(5.0f);
    lfo.reset(0.0f);
    float prev = lfo.next(), peak = 0.0f;
    int rising = 0;
    for (int i = 1; i < 48000 + 10; ++i) {
        const float v = lfo.next();
        if (prev < 0.0f && v >= 0.0f) ++rising;
        peak = std::fmax(peak, std::fabs(v));
        prev = v;
    }
    CHECK_EQ(rising, 5);
    CHECK_NEAR(peak, 1.0f, 0.01);
    // Aproksimasi sinus: galat di bawah 0,2%.
    lfo.setRate(1.0f);
    lfo.reset(0.125f);
    CHECK_NEAR(lfo.next(), std::sin(0.25 * 3.14159265358979), 0.002);
}

TEST(frac_delay_reads_fractional_position) {
    FracDelay d;
    d.prepare(64);
    for (int i = 0; i <= 20; ++i) d.write(static_cast<float>(i));
    CHECK_NEAR(d.read(0.0f), 20.0, 1e-6);
    CHECK_NEAR(d.read(2.5f), 17.5, 1e-6);
    CHECK_NEAR(d.read(64.0f), 0.0, 1e-6);   // belum pernah ditulis
    CHECK_NEAR(d.read(1000.0f), 0.0, 1e-6); // dijepit ke panjang maksimum
    CHECK_NEAR(d.read(-5.0f), 20.0, 1e-6);
    d.reset();
    CHECK_NEAR(d.read(0.0f), 0.0, 1e-6);
}

TEST(svf_stays_bounded_under_fast_modulation) {
    Svf f;
    uint32_t x = 3;
    float peak = 0.0f, lp = 0, bp = 0, hp = 0;
    for (int i = 0; i < 48000; ++i) {
        x = x * 1664525u + 1013904223u;
        const float in = (static_cast<float>(x >> 8) / 8388608.0f - 1.0f) * 0.5f;
        f.set((i & 64) ? 20000.0f : 20.0f, 12.0f);
        f.tick(in, lp, bp, hp);
        peak = std::fmax(peak, std::fmax(std::fabs(lp), std::fmax(std::fabs(bp), std::fabs(hp))));
    }
    CHECK(std::isfinite(peak));
    CHECK(peak < 50.0f);
}

TEST(svf_lowpass_attenuates_high_frequency) {
    Svf f;
    f.set(1000.0f, 0.707f);
    float lp = 0, bp = 0, hp = 0, peak = 0.0f;
    for (int i = 0; i < 9600; ++i) {
        f.tick(static_cast<float>(std::sin(2.0 * 3.14159265358979 * 8000.0 * i / 48000.0)), lp, bp, hp);
        if (i > 4800) peak = std::fmax(peak, std::fabs(lp));
    }
    CHECK(peak < 0.03f);  // lebih dari 30 dB di bawah masukan
}

TEST(ducker_reduces_wet_while_dry_is_loud) {
    Ducker d;
    float g = 1.0f;
    for (int i = 0; i < 4800; ++i) g = d.gain(0.5f, -0.5f, 1.0f);
    CHECK(g < 0.15f);
    for (int i = 0; i < 96000; ++i) g = d.gain(0.0f, 0.0f, 1.0f);
    CHECK(g > 0.98f);
    CHECK_NEAR(d.gain(0.9f, 0.9f, 0.0f), 1.0f, 1e-6);
}
