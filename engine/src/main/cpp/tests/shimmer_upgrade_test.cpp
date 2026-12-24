// Tes peningkatan node Shimmer hasil pemindahan DSP Pendar dan tiga perbaikan audit audio:
// pantulan awal ~7 ms, korelasi stereo ramah mono, dan oktaf bawah + atas yang hidup di mode dua arah.
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <vector>

#include "node_test_util.h"
#include "test_harness.h"

using namespace engine;
using namespace nodetest;

TEST(shimmer_starts_early_around_7ms) {
    Buf impulse(9600);
    impulse.l[0] = impulse.r[0] = 1.0f;
    const Buf out = run(kShimmer, {0.8f, 8.0f, 0.3f, 0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 20.0f, 20000.0f, 2.0f, 0.0f, 0.0f}, impulse);
    float earlyPeak = 0.0f;
    for (size_t i = 0; i < 600; ++i) earlyPeak = std::max(earlyPeak, std::fabs(out.l[i]));
    CHECK(earlyPeak > 1e-3f);
    size_t first = out.size();
    for (size_t i = 0; i < out.size(); ++i) {
        if (std::fabs(out.l[i]) > 0.02f * earlyPeak) {
            first = i;
            break;
        }
    }
    CHECK(first < 12 * 48);  // pantulan awal di bawah 12 ms
}

TEST(shimmer_stereo_correlation_is_mono_safe) {
    Buf held = sine(4 * 48000, 440.0, 0.35f);
    held.r = held.l;
    const Buf out = run(kShimmer, {0.8f, 8.0f, 0.3f, 0.88f, 0.0f, 1.0f, 0.0f, 0.0f, 100.0f, 18000.0f, 2.0f, 1.0f, 0.5f}, held);
    double lr = 0.0, ll = 0.0, rr = 0.0;
    for (size_t i = 48000; i < out.size(); ++i) {
        const double l = out.l[i], r = out.r[i];
        lr += l * r;
        ll += l * l;
        rr += r * r;
    }
    const double corr = lr / std::sqrt(ll * rr + 1e-30);
    std::printf("    korelasi stereo shimmer: %+.3f\n", corr);
    CHECK(corr >= -0.15 && corr <= 0.35);
}

TEST(shimmer_both_directions_keeps_sub_octave_and_upper_octave) {
    Buf in = sine(6 * 48000, 440.0, 0.35f);
    for (size_t i = 3 * 48000; i < in.size(); ++i) in.l[i] = in.r[i] = 0.0f;
    const Buf out = run(kShimmer, {0.8f, 8.0f, 0.3f, 0.88f, 2.0f, 1.0f, 0.0f, 0.0f, 20.0f, 20000.0f, 2.0f, 1.0f, 0.5f}, in);
    auto bestNear = [&](double target, size_t from, size_t to) {
        double best = 0.0;
        for (double f = target * 0.97; f <= target * 1.03; f += 0.5) best = std::max(best, amplitudeAt(out.l, f, from, to));
        return best;
    };
    const double fund = bestNear(440.0, 2 * 48000, 3 * 48000);
    const double sub = bestNear(220.0, 3 * 48000, 5 * 48000);
    const double oct = bestNear(880.0, 3 * 48000, 5 * 48000);
    std::printf("    mode dua arah: 220 %.1f dB, 880 %.1f dB (terhadap 440)\n", db(sub / fund), db(oct / fund));
    CHECK(db(sub / fund) > -20.0);
    CHECK(db(oct / fund) > -20.0);
}

TEST(shimmer_both_directions_stays_stable_on_room_noise_sweep) {
    const Buf room = noise(10 * 48000, 0.013f);  // sekitar -41 dBFS RMS
    for (const float tail : {1.0f, 4.0f, 8.0f, 20.0f}) {
        for (const float interval : {0.0f, 1.0f, 2.0f}) {
            const Buf out = run(kShimmer, {0.8f, tail, 0.3f, 1.0f, 2.0f, 1.0f, 0.0f, 0.0f, 20.0f, 20000.0f, interval, 1.0f, 1.0f}, room);
            const double early = rms(out.l, 1 * 48000, 3 * 48000);
            const double late = rms(out.l, 8 * 48000, 10 * 48000);
            CHECK(late < 1.8 * early + 0.002);
            CHECK(peak(out.l, 0, out.size()) < 2.0f);
        }
    }
}
