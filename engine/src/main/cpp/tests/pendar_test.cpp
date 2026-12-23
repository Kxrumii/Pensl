// Node Pendar (Tahap 3c): chorus tiga suara dan reverb. Parameter: drift, width, tail, bright, blend, mix.
// Angka acuan reverb berasal dari pengukuran Purpl (tail 8 s, bright 0,7).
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

// blend 0 = chorus saja, 1 = reverb saja.
std::vector<float> chorusOnly(float drift, float width, float mix = 1.0f) {
    return {drift, width, 8.0f, 0.7f, 0.0f, mix};
}

std::vector<float> reverbOnly(float tail, float bright) { return {0.45f, 0.7f, tail, bright, 1.0f, 1.0f}; }

// Klik pendek 8 sampel berbentuk Hann di awal buffer sepanjang `seconds`.
Buf tick(double seconds) {
    Buf in(static_cast<size_t>(seconds * kRate));
    for (int i = 0; i < 8; ++i)
        in.l[static_cast<size_t>(i)] = in.r[static_cast<size_t>(i)] =
            0.35f * static_cast<float>(0.5 - 0.5 * std::cos(2.0 * kPi * (i + 0.5) / 8.0));
    return in;
}

double energy(const std::vector<float>& x, double from, double to) {
    double e = 0;
    for (size_t i = static_cast<size_t>(from * kRate); i < static_cast<size_t>(to * kRate) && i < x.size(); ++i)
        e += static_cast<double>(x[i]) * x[i];
    return e;
}

double powerDb(double ratio) { return 10.0 * std::log10(ratio + 1e-20); }

Buf clicks(int count, int spacing) {
    Buf in(static_cast<size_t>(count * spacing));
    for (int c = 0; c < count; ++c) in.l[static_cast<size_t>(c * spacing)] = in.r[static_cast<size_t>(c * spacing)] = 1.0f;
    return in;
}

}  // namespace

TEST(pendar_chorus_makes_three_delayed_copies) {
    const Buf out = run(kPendar, chorusOnly(0.0f, 0.0f), clicks(1, kRate / 10));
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
        const Buf out = run(kPendar, chorusOnly(drift, 0.0f), clicks(80, spacing));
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
    const Buf mono = run(kPendar, chorusOnly(0.45f, 0.0f), sine(kRate, 500.0, 0.5f));
    for (size_t i = 0; i < mono.size(); ++i)
        if (mono.l[i] != mono.r[i]) {
            CHECK(mono.l[i] == mono.r[i]);
            break;
        }
    const Buf wide = run(kPendar, chorusOnly(0.45f, 0.7f), sine(kRate, 500.0, 0.5f));
    double diff = 0;
    for (size_t i = 0; i < wide.size(); ++i) diff += std::fabs(wide.l[i] - wide.r[i]);
    CHECK(diff / static_cast<double>(wide.size()) > 0.02);
}

TEST(pendar_chorus_keeps_level_and_trims_band_edges) {
    const int n = 6 * kRate;
    const auto level = [&](double hz) {
        const Buf in = sine(n, hz, 0.5f);
        const Buf out = run(kPendar, chorusOnly(1.0f, 0.7f), in);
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
    const Buf out = run(kPendar, chorusOnly(1.0f, 1.0f, 0.0f), in);
    CHECK_NEAR(rms(out.l, 0, kRate), rms(in.l, 0, kRate), 1e-9);
}

TEST(pendar_chorus_drift_change_has_no_zip) {
    const Buf in = sine(2 * kRate, 220.0, 0.5f);
    auto node = make(kPendar, chorusOnly(0.1f, 0.7f));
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

TEST(pendar_reverb_starts_early_and_builds_up) {
    const Buf out = run(kPendar, reverbOnly(8.0f, 0.7f), tick(1.0));
    size_t first = 0;
    while (first < out.size() && std::fabs(out.l[first]) < 1e-4f && std::fabs(out.r[first]) < 1e-4f) ++first;
    const double ms = 1000.0 * static_cast<double>(first) / kRate;
    CHECK(ms > 5.0);
    CHECK(ms < 10.0);
    const double early = energy(out.l, 0.025, 0.125) / 0.1;
    const double late = energy(out.l, 0.175, 0.3) / 0.125;
    CHECK_NEAR(powerDb(early / late), -6.4, 3.0);
}

TEST(pendar_reverb_level_matches_reference) {
    const Buf in = tick(10.0);
    const double source = energy(in.l, 0.0, 0.01);
    const auto level = [&](float tail) {
        const Buf out = run(kPendar, reverbOnly(tail, 0.7f), in);
        return powerDb(0.5 * (energy(out.l, 0.03, 6.0) + energy(out.r, 0.03, 6.0)) / source);
    };
    CHECK_NEAR(level(8.0f), 2.7, 1.5);
    CHECK_NEAR(level(2.0f), -1.9, 1.5);  // level tidak dikompensasi terhadap panjang ekor
}

TEST(pendar_reverb_tail_follows_rt60) {
    // bright 1 = tanpa damping, jadi penurunan seluruh pita mengikuti tail: 60 dB per 1,03 x tail.
    const Buf longTail = run(kPendar, reverbOnly(8.0f, 1.0f), tick(5.0));
    const double a = powerDb(energy(longTail.l, 1.0, 2.0) / energy(longTail.l, 3.0, 4.0));
    CHECK_NEAR(a, 60.0 * 2.0 / (1.03 * 8.0), 2.5);
    const Buf shortTail = run(kPendar, reverbOnly(2.0f, 1.0f), tick(2.0));
    const double b = powerDb(energy(shortTail.l, 0.5, 0.75) / energy(shortTail.l, 1.0, 1.25));
    CHECK_NEAR(b, 60.0 * 0.5 / (1.03 * 2.0), 2.5);
}

TEST(pendar_reverb_bright_controls_high_decay) {
    const Buf in = tick(3.0);
    const auto highShare = [&](float bright) {
        const Buf out = run(kPendar, reverbOnly(8.0f, bright), in);
        return bandShareDb(out.l, kRate, 2 * kRate, 6000.0, 12000.0);
    };
    CHECK(highShare(1.0f) - highShare(0.0f) > 10.0);
    CHECK(highShare(1.0f) - highShare(0.7f) > 1.0);
}

TEST(pendar_reverb_left_and_right_differ) {
    const Buf out = run(kPendar, reverbOnly(8.0f, 0.7f), tick(2.0));
    double lr = 0, ll = 0, rr = 0;
    for (size_t i = kRate / 5; i < out.size(); ++i) {
        lr += static_cast<double>(out.l[i]) * out.r[i];
        ll += static_cast<double>(out.l[i]) * out.l[i];
        rr += static_cast<double>(out.r[i]) * out.r[i];
    }
    CHECK(std::fabs(lr / std::sqrt(ll * rr + 1e-30)) < 0.2);
}

TEST(pendar_reverb_tail_is_modulated) {
    // Tanpa modulasi, reverb hanya mengubah level dan fase nada tunak. Goyang 0 supaya chorus diam.
    const Buf in = sine(8 * kRate, 3000.0, 0.25f);
    const Buf out = run(kPendar, {0.0f, 0.0f, 8.0f, 0.7f, 1.0f, 1.0f}, in);
    const size_t from = 5 * kRate, to = 7 * kRate;
    const double carrier = amplitudeAt(out.l, 3000.0, from, to) / std::sqrt(2.0);
    CHECK(carrier < 0.6 * rms(out.l, from, to));
}

TEST(pendar_blend_half_adds_chorus_and_reverb) {
    const Buf in = noise(kRate, 0.25f);
    const Buf chorus = run(kPendar, chorusOnly(0.45f, 0.7f), in);
    const Buf reverb = run(kPendar, reverbOnly(8.0f, 0.7f), in);
    const Buf both = run(kPendar, {0.45f, 0.7f, 8.0f, 0.7f, 0.5f, 1.0f}, in);
    double residual = 0;
    for (size_t i = 0; i < both.size(); ++i) {
        const float d = both.l[i] - chorus.l[i] - reverb.l[i];
        residual += static_cast<double>(d) * d;
    }
    CHECK(std::sqrt(residual / static_cast<double>(both.size())) < 1e-3 * rms(both.l, 0, both.size()));
}

TEST(pendar_reverb_modulation_adds_no_noise) {
    // Modulasi jalur hanya boleh melebarkan nada sedikit. Desis jauh di atas nada membuat ekor terdengar kasar.
    const Buf in = sine(7 * kRate, 3000.0, 0.25f);
    const Buf out = run(kPendar, {0.0f, 0.0f, 8.0f, 0.7f, 1.0f, 1.0f}, in);
    const size_t n = 1 << 16, from = 5 * kRate;
    std::vector<float> windowed(n);
    for (size_t i = 0; i < n; ++i)
        windowed[i] = out.l[from + i] *
                      static_cast<float>(0.5 - 0.5 * std::cos(2.0 * kPi * static_cast<double>(i) / static_cast<double>(n)));
    CHECK(bandShareDb(windowed, 0, n, 4000.0, 24000.0) < -72.0);
}

TEST(pendar_reverb_keeps_top_octave_at_full_bright) {
    // Interpolasi yang meredam tiap putaran akan memendekkan ekor frekuensi tinggi.
    const Buf out = run(kPendar, reverbOnly(8.0f, 1.0f), tick(4.0));
    const double early = bandShareDb(out.l, kRate, 3 * kRate / 2, 8000.0, 14000.0);
    const double late = bandShareDb(out.l, 3 * kRate, 7 * kRate / 2, 8000.0, 14000.0);
    CHECK(late - early > -5.0);
}
