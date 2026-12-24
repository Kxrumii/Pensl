// Tes peningkatan node Shimmer hasil pemindahan DSP Pendar dan tiga perbaikan audit audio:
// pantulan awal ~7 ms, korelasi stereo ramah mono, dan oktaf bawah + atas yang hidup di mode dua arah.
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <vector>

#include "../graph/compiled_graph.h"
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

namespace {
GraphDesc buildPendarGraph(bool bypassChorus = false, bool bypassShimmer = false,
                           float pitchMix = 0.0f, float satMix = 0.0f) {
    GraphDesc g;
    g.nodes.push_back({0, kSource, false, {}});
    g.nodes.push_back({1, kPitch, false, {7.0f, 0.0f, pitchMix}});
    g.nodes.push_back({2, kChorus, bypassChorus, {0.40f, 3.4f, 1.0f, 0.70f, 3.0f, 120.0f, 7500.0f}});
    g.nodes.push_back({3, kMix, false, {1.0f, 1.0f, 1.0f, 1.0f}});
    g.nodes.push_back({4, kShimmer, bypassShimmer,
                       {0.8f, 8.0f, 0.3f, 0.88f, 0.0f, 1.0f, 0.0f, 0.0f, 100.0f, 18000.0f, 2.0f, 1.0f, 0.5f}});
    g.nodes.push_back({5, kMix, false, {0.85f, 1.35f, 1.0f, 1.0f}});
    g.nodes.push_back({6, kSaturation, false, {6.0f, 12000.0f, 0.0f, satMix, 0.0f}});
    g.nodes.push_back({7, kEq3, false, {250.0f, 0.0f, 1000.0f, 0.0f, 0.8f, 4000.0f, 0.0f}});
    g.nodes.push_back({8, kMix, false, {0.5f, 0.5f, 1.0f, 1.0f}});
    g.nodes.push_back({9, kLimiter, false, {-1.0f, 50.0f}});
    g.nodes.push_back({10, kOutput, false, {}});
    g.edges = {
        {0, 1, 0}, {1, 2, 0}, {0, 3, 0}, {2, 3, 1}, {3, 4, 0}, {2, 5, 0}, {4, 5, 1},
        {5, 6, 0}, {6, 7, 0}, {0, 8, 0}, {7, 8, 1}, {8, 9, 0}, {9, 10, 0},
    };
    return g;
}

Buf renderGraph(const GraphDesc& desc, const Buf& in) {
    GraphError err{};
    auto graph = CompiledGraph::compile(desc, &err);
    CHECK(graph != nullptr);
    Buf out(in.size());
    graph->process(in.l.data(), in.r.data(), out.l.data(), out.r.data(), static_cast<int>(in.size()));
    return out;
}

double diffRms(const Buf& a, const Buf& b, size_t from, size_t to) {
    double sum = 0.0;
    for (size_t i = from; i < to; ++i) {
        const double dl = a.l[i] - b.l[i];
        const double dr = a.r[i] - b.r[i];
        sum += 0.5 * (dl * dl + dr * dr);
    }
    return std::sqrt(sum / static_cast<double>(to - from));
}
}  // namespace

TEST(pendar_preset_branch_contributions_and_mono_safety) {
    const size_t activeFrames = 3 * 48000;
    const size_t totalFrames = 6 * 48000;
    Buf in(totalFrames);
    for (size_t i = 0; i < activeFrames; ++i) {
        const float s = 0.30f * static_cast<float>(std::sin(2.0 * M_PI * 440.0 * static_cast<double>(i) / 48000.0));
        in.l[i] = in.r[i] = s;
    }

    const Buf base = renderGraph(buildPendarGraph(), in);
    const Buf noChorus = renderGraph(buildPendarGraph(true, false), in);
    const Buf noShimmer = renderGraph(buildPendarGraph(false, true), in);
    const Buf withPitch = renderGraph(buildPendarGraph(false, false, 0.5f, 0.0f), in);
    const Buf withSat = renderGraph(buildPendarGraph(false, false, 0.0f, 0.5f), in);

    double lr = 0.0, ll = 0.0, rr = 0.0;
    float maxAbs = 0.0f;
    for (size_t i = 0; i < totalFrames; ++i) {
        CHECK(std::isfinite(base.l[i]) && std::isfinite(base.r[i]));
        maxAbs = std::max(maxAbs, std::max(std::fabs(base.l[i]), std::fabs(base.r[i])));
        if (i >= 48000) {
            lr += base.l[i] * base.r[i];
            ll += base.l[i] * base.l[i];
            rr += base.r[i] * base.r[i];
        }
    }
    const double corr = lr / std::sqrt(ll * rr + 1e-30);
    const double bodyRms = rms(base.l, 48000, activeFrames);
    const double tailRms = rms(base.l, activeFrames + 24000, totalFrames);
    const double noShimmerTailRms = rms(noShimmer.l, activeFrames + 24000, totalFrames);
    const double chorusDiff = diffRms(base, noChorus, 48000, activeFrames);
    const double pitchDiff = diffRms(base, withPitch, 48000, activeFrames);
    const double satDiff = diffRms(base, withSat, 48000, activeFrames);

    std::printf("    Pendar: peak=%.3f bodyRms=%.3f tailRms=%.4f corr=%+.3f | Δchorus=%.4f ΔshimmerTail=%.4f Δpitch=%.4f Δsat=%.4f\n",
                maxAbs, bodyRms, tailRms, corr, chorusDiff, tailRms - noShimmerTailRms, pitchDiff, satDiff);

    CHECK(maxAbs <= 1.0f);
    CHECK(tailRms > 0.005);
    CHECK(corr >= -0.15);
    CHECK(chorusDiff > 0.01);
    CHECK(tailRms > noShimmerTailRms + 0.005);
    CHECK(pitchDiff > 0.01);
    CHECK(satDiff > 0.01);
}
