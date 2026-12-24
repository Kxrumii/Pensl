// Blok DSP efek kreatif: LFO, delay fraksional, filter TPT, dan ducking.
#include <cmath>
#include <cstdint>

#include "../dsp/duck.h"
#include "../dsp/frac_delay.h"
#include "../dsp/lfo.h"
#include "../dsp/sustain_detector.h"
#include "../dsp/svf.h"
#include "../dsp/granular_pitch.h"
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

TEST(sustain_opens_on_held_note) {
    SustainDetector d;
    d.reset();
    float last = 0.0f;
    for (int i = 0; i < 72000; ++i) {
        const float x = 0.3f * static_cast<float>(std::sin(2.0 * 3.14159265358979 * 220.0 * i / 48000.0));
        last = d.tick(x, x);
    }
    CHECK(last > 0.8f);
}

TEST(sustain_stays_closed_on_short_notes) {
    SustainDetector d;
    d.reset();
    float peak = 0.0f;
    for (int i = 0; i < 144000; ++i) {
        const bool on = i % 12000 < 4800;  // ketukan 100 ms tiap 250 ms
        const float x = on ? 0.3f * static_cast<float>(std::sin(2.0 * 3.14159265358979 * 440.0 * i / 48000.0)) : 0.0f;
        peak = std::fmax(peak, d.tick(x, x));
    }
    CHECK(peak < 0.2f);
}

TEST(sustain_ignores_noise_floor) {
    SustainDetector d;
    d.reset();
    float peak = 0.0f;
    uint32_t state = 5;
    for (int i = 0; i < 144000; ++i) {
        state = state * 1664525u + 1013904223u;
        const float x = 0.0031f * (static_cast<float>(state >> 8) / 8388608.0f - 1.0f);  // sekitar -55 dBFS RMS
        peak = std::fmax(peak, d.tick(x, x));
    }
    CHECK(peak < 0.05f);
}

TEST(frac_delay_six_point_reads_a_ramp_across_the_wrap) {
    // Lagrange enam titik tepat untuk garis lurus, termasuk saat pembacaan melintasi ujung buffer.
    FracDelay d;
    d.prepare(40);
    int worst = 0;
    for (int n = 0; n < 200; ++n) {
        d.write(static_cast<float>(n));
        if (n < 40) continue;
        for (float delay = 2.0f; delay <= 36.5f; delay += 0.75f)
            if (std::fabs(d.readSixPoint(delay) - (static_cast<float>(n) - delay)) > 1e-3f) ++worst;
    }
    CHECK_EQ(worst, 0);
}

TEST(granular_pitch_advance_keeps_phase_delay_and_ratio_ramps) {
    GranularPitch full, dry;
    full.prepare();
    dry.prepare();
    float l[97], r[97], a[97], b[97], c[97], d[97];
    for (int block = 0; block < 110; ++block) {
        if (block == 0 || block == 15 || block == 48 || block == 95) {
            const float ratio = block == 0 ? 1.5f : block == 48 ? 0.75f : 1.0f;
            full.setRatio(ratio);
            dry.setRatio(ratio);
        }
        for (int i = 0; i < 97; ++i) {
            l[i] = static_cast<float>((block + 17 * i) % 43) / 43.0f;
            r[i] = static_cast<float>((3 * block - i) % 29) / 29.0f;
        }
        full.process(l, r, a, b, 97);
        if (block % 9 != 8) {
            dry.advance(l, r, 97);
        } else {
            dry.process(l, r, c, d, 97);
            for (int i = 0; i < 97; ++i) {
                CHECK(a[i] == c[i]);
                CHECK(b[i] == d[i]);
            }
        }
    }
}

TEST(granular_pitch_process_mono_matches_stereo_bit_for_bit) {
    GranularPitch stereo, mono;
    stereo.prepare();
    mono.prepare();
    float in[97], l[97], r[97], out[97];
    for (int block = 0; block < 110; ++block) {
        if (block == 0 || block == 15 || block == 48 || block == 95) {
            const float ratio = block == 0 ? 1.5f : block == 48 ? 0.75f : 1.0f;
            stereo.setRatio(ratio);
            mono.setRatio(ratio);
        }
        for (int i = 0; i < 97; ++i) {
            in[i] = static_cast<float>((block + 17 * i) % 43) / 43.0f - 0.5f;
        }
        stereo.process(in, in, l, r, 97);
        mono.processMono(in, out, 97);
        for (int i = 0; i < 97; ++i) {
            CHECK(l[i] == out[i]);
            CHECK(r[i] == out[i]);
        }
    }
}

TEST(frac_delay_six_point_matches_reference_polynomial_across_wrap) {
    FracDelay d;
    const int maxDelay = 40;
    d.prepare(maxDelay);
    std::vector<float> hist;
    for (int n = 0; n < 120; ++n) {
        const float v = static_cast<float>(std::sin(0.37 * n) + 0.4 * std::cos(1.13 * n));
        hist.push_back(v);
        d.write(v);
        if (n < maxDelay) continue;
        for (float delay = 2.0f; delay <= 37.0f; delay += 0.37f) {
            const int whole = static_cast<int>(delay);
            const float t = delay - static_cast<float>(whole);
            const float p2 = t + 2.0f, p1 = t + 1.0f, m1 = t - 1.0f, m2 = t - 2.0f, m3 = t - 3.0f;
            const float left = p2 * p1, right = m2 * m3;
            const float ref =
                -p1 * t * m1 * right * hist[static_cast<size_t>(n - (whole - 2))] / 120.0f +
                p2 * t * m1 * right * hist[static_cast<size_t>(n - (whole - 1))] / 24.0f -
                left * m1 * right * hist[static_cast<size_t>(n - whole)] / 12.0f +
                left * t * right * hist[static_cast<size_t>(n - (whole + 1))] / 12.0f -
                left * t * m1 * m3 * hist[static_cast<size_t>(n - (whole + 2))] / 24.0f +
                left * t * m1 * m2 * hist[static_cast<size_t>(n - (whole + 3))] / 120.0f;
            CHECK_NEAR(d.readSixPoint(delay), ref, 1e-6);
        }
    }
}
