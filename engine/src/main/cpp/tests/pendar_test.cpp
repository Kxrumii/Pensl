// Node Pendar (Tahap 3c). Modul 1: chorus tiga suara. Parameter: drift, width, mix.
#include <algorithm>
#include <cmath>
#include <vector>

#include "node_test_util.h"
#include "test_harness.h"

using namespace engine;
using namespace nodetest;

namespace {

constexpr int kRate = 48000;

struct Tap {
    double ms;
    float level;
};

// Puncak |x| pada 40 ms sesudah `start`, berjarak minimal 1 ms.
std::vector<Tap> taps(const std::vector<float>& x, int start, float ambang) {
    std::vector<Tap> out;
    for (int i = start; i < start + 40 * kRate / 1000 && i < static_cast<int>(x.size());) {
        if (std::fabs(x[static_cast<size_t>(i)]) < ambang) {
            ++i;
            continue;
        }
        int best = i;
        for (int k = i; k < i + kRate / 1000 && k < static_cast<int>(x.size()); ++k)
            if (std::fabs(x[static_cast<size_t>(k)]) > std::fabs(x[static_cast<size_t>(best)])) best = k;
        out.push_back({1000.0 * (best - start) / kRate, std::fabs(x[static_cast<size_t>(best)])});
        i = best + kRate / 1000;
    }
    return out;
}

Buf clicks(int count, int spacing) {
    Buf in(static_cast<size_t>(count * spacing));
    for (int c = 0; c < count; ++c) in.l[static_cast<size_t>(c * spacing)] = in.r[static_cast<size_t>(c * spacing)] = 1.0f;
    return in;
}

}  // namespace

TEST(pendar_chorus_makes_three_delayed_copies) {
    const Buf out = run(kPendar, {0.0f, 0.0f, 1.0f}, clicks(1, kRate / 10));
    const auto t = taps(out.l, 0, 0.02f);  // low-pass memangkas puncak klik
    CHECK_EQ(t.size(), static_cast<size_t>(3));
    if (t.size() != 3) return;
    CHECK_NEAR(t[0].ms, 13.0, 0.2);
    CHECK_NEAR(t[1].ms, 15.8, 0.2);
    CHECK_NEAR(t[2].ms, 17.4, 0.2);
    CHECK(t[2].level < 0.3f * t[0].level);  // suara ketiga jauh lebih pelan tanpa goyang
}

TEST(pendar_chorus_drift_moves_the_copies) {
    const int spacing = kRate / 10;
    for (const float drift : {0.0f, 1.0f}) {
        const Buf out = run(kPendar, {drift, 0.0f, 1.0f}, clicks(80, spacing));
        double lo = 100.0, hi = 0.0;
        for (int c = 0; c < 80; ++c) {
            const auto t = taps(out.l, c * spacing, 0.12f);
            if (t.empty()) continue;
            lo = std::min(lo, t[0].ms);
            hi = std::max(hi, t[0].ms);
        }
        if (drift == 0.0f) {
            CHECK_NEAR(hi - lo, 0.0, 0.1);
        } else {
            CHECK(hi - lo > 4.0);
            CHECK(lo > 6.5);
        }
    }
}

TEST(pendar_chorus_width_zero_is_mono) {
    const Buf in = noise(kRate, 0.5f);
    const Buf mono = run(kPendar, {0.45f, 0.0f, 1.0f}, sine(kRate, 500.0, 0.5f));
    for (size_t i = 0; i < mono.size(); ++i)
        if (mono.l[i] != mono.r[i]) {
            CHECK(mono.l[i] == mono.r[i]);
            break;
        }
    const Buf wide = run(kPendar, {0.45f, 0.7f, 1.0f}, sine(kRate, 500.0, 0.5f));
    double diff = 0;
    for (size_t i = 0; i < wide.size(); ++i) diff += std::fabs(wide.l[i] - wide.r[i]);
    CHECK(diff / static_cast<double>(wide.size()) > 0.02);
}

TEST(pendar_chorus_keeps_level_and_trims_band_edges) {
    const int n = 6 * kRate;
    const auto level = [&](double hz) {
        const Buf in = sine(n, hz, 0.5f);
        const Buf out = run(kPendar, {1.0f, 0.7f, 1.0f}, in);
        return db(rms(out.l, kRate, n) / rms(in.l, kRate, n));
    };
    const double mid = level(1000.0);
    CHECK(mid > -1.5);  // Purpl: chorus keluar kira-kira setara masukannya
    CHECK(mid < 2.0);
    CHECK(level(60.0) < mid - 18.0);
    CHECK(level(16000.0) < mid - 8.0);
}

TEST(pendar_chorus_mix_zero_is_dry) {
    const Buf in = noise(kRate, 0.5f);
    const Buf out = run(kPendar, {1.0f, 1.0f, 0.0f}, in);
    CHECK_NEAR(rms(out.l, 0, kRate), rms(in.l, 0, kRate), 1e-9);
}

TEST(pendar_chorus_drift_change_has_no_zip) {
    const Buf in = sine(2 * kRate, 220.0, 0.5f);
    auto node = make(kPendar, {0.1f, 0.7f, 1.0f});
    Buf out(in.size());
    float before = 0.0f, after = 0.0f;
    for (size_t pos = 0; pos < in.size(); pos += 128) {
        if (pos == static_cast<size_t>(kRate) / 128 * 128) node->setParam(0, 1.0f);
        const int n = static_cast<int>(std::min<size_t>(128, in.size() - pos));
        const StereoIn si{in.l.data() + pos, in.r.data() + pos};
        node->process(&si, 1, StereoOut{out.l.data() + pos, out.r.data() + pos}, n);
    }
    for (size_t i = 4800; i < out.size(); ++i) {
        const float step = std::fabs(out.l[i] - out.l[i - 1]);
        if (i < static_cast<size_t>(kRate) - 128) before = std::max(before, step);
        else after = std::max(after, step);
    }
    CHECK(after < 2.0f * before);
}
