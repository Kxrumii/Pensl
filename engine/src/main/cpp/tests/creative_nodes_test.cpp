// Perilaku node efek kreatif (Tahap 3).
#include <cmath>

#include "node_test_util.h"
#include "test_harness.h"

using namespace engine;
using namespace nodetest;

// Saturation: driveDb, toneHz, outputDb, mix
TEST(saturation_dry_mix_and_small_signal_are_transparent) {
    const Buf in = sine(48000, 500.0, 0.0316f);
    const Buf dry = run(kSaturation, {24.0f, 12000.0f, 0.0f, 0.0f}, in);
    CHECK_NEAR(peak(dry.l, 0, 48000), peak(in.l, 0, 48000), 1e-7);
    const Buf clean = run(kSaturation, {0.0f, 20000.0f, 0.0f, 1.0f}, in);
    CHECK_NEAR(db(rms(clean.l, 4800, 48000) / rms(in.l, 4800, 48000)), 0.0, 0.1);
}

TEST(saturation_drive_adds_harmonics_and_stays_below_full_scale) {
    const Buf in = sine(48000, 500.0, 0.5f);
    const Buf out = run(kSaturation, {36.0f, 20000.0f, 0.0f, 1.0f}, in);
    const double h1 = amplitudeAt(out.l, 500.0, 4800, 48000);
    const double h3 = amplitudeAt(out.l, 1500.0, 4800, 48000);
    CHECK(db(h3 / h1) > -20.0);
    CHECK(peak(out.l, 0, 48000) <= 1.0f);
}

// Tremolo: rateHz, depth, shape, stereoPhase
TEST(tremolo_depth_zero_is_transparent_and_full_depth_pulses_at_rate) {
    const Buf in = noise(48000, 0.5f);
    const Buf off = run(kTremolo, {4.0f, 0.0f, 0.5f, 0.0f}, in);
    CHECK_NEAR(rms(off.l, 0, 48000), rms(in.l, 0, 48000), 1e-9);

    Buf dc(48000);
    for (size_t i = 0; i < dc.size(); ++i) dc.l[i] = dc.r[i] = 0.5f;
    const Buf out = run(kTremolo, {4.0f, 1.0f, 0.0f, 0.0f}, dc);
    int dips = 0;
    bool low = false;
    for (float v : out.l) {
        if (!low && v < 0.02f) {
            ++dips;
            low = true;
        }
        if (low && v > 0.2f) low = false;
    }
    CHECK_EQ(dips, 4);
}

TEST(tremolo_stereo_phase_moves_channels_opposite) {
    Buf dc(48000);
    for (size_t i = 0; i < dc.size(); ++i) dc.l[i] = dc.r[i] = 0.5f;
    const Buf out = run(kTremolo, {2.0f, 1.0f, 0.0f, 1.0f}, dc);
    double sum = 0;
    for (size_t i = 0; i < out.size(); ++i) sum += out.l[i] + out.r[i];
    CHECK_NEAR(sum / 48000.0, 0.5, 0.01);                     // saling melengkapi
    CHECK_NEAR(out.l[6000] + out.r[6000], 0.5, 0.01);         // puncak L = lembah R
    CHECK(std::fabs(out.l[6000] - out.r[6000]) > 0.45f);
}

// Filter: mode, cutoffHz, q, lfoRateHz, lfoDepthOct
TEST(filter_lowpass_and_highpass_attenuate_the_other_side) {
    const Buf high = sine(48000, 8000.0, 0.5f);
    const Buf low = sine(48000, 125.0, 0.5f);
    const Buf lp = run(kFilter, {0.0f, 1000.0f, 0.707f, 0.5f, 0.0f}, high);
    CHECK(db(rms(lp.l, 4800, 48000) / rms(high.l, 4800, 48000)) < -30.0);
    const Buf hp = run(kFilter, {1.0f, 1000.0f, 0.707f, 0.5f, 0.0f}, low);
    CHECK(db(rms(hp.l, 4800, 48000) / rms(low.l, 4800, 48000)) < -30.0);
}

TEST(filter_lfo_sweeps_the_cutoff) {
    const Buf in = sine(48000, 3000.0, 0.5f);
    const Buf out = run(kFilter, {0.0f, 1000.0f, 0.707f, 1.0f, 2.0f}, in);
    const double top = rms(out.l, 10000, 14000);     // sekitar 0,25 s: cutoff 4 kHz
    const double bottom = rms(out.l, 34000, 38000);  // sekitar 0,75 s: cutoff 250 Hz
    CHECK(db(top / bottom) > 30.0);
}
