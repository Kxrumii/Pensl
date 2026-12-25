// Perilaku node efek kreatif (Tahap 3).
#include <cmath>
#include <tuple>
#include <set>
#include <cstdio>

#include "../core/smoothed_value.h"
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

// Chorus: rateHz, depthMs, mix, width
TEST(chorus_dry_width_zero_and_fixed_delay) {
    const Buf in = noise(48000, 0.3f);
    Buf mono = in;
    mono.r = mono.l;
    const Buf dry = run(kChorus, {0.8f, 4.0f, 0.0f, 1.0f}, mono);
    CHECK_NEAR(rms(dry.l, 0, 48000), rms(mono.l, 0, 48000), 1e-9);
    const Buf narrow = run(kChorus, {0.8f, 4.0f, 0.7f, 0.0f}, mono);
    for (size_t i = 0; i < narrow.size(); i += 97) CHECK_NEAR(narrow.l[i], narrow.r[i], 1e-7);
    Buf impulse(2000);
    impulse.l[0] = impulse.r[0] = 1.0f;
    const Buf fixed = run(kChorus, {2.0f, 0.0f, 1.0f, 0.0f}, impulse);
    CHECK(peak(fixed.l, 622, 627) > 0.5f);  // suara 0 sekitar 13,0 ms
    CHECK(peak(fixed.l, 756, 762) > 0.3f);  // suara 1 sekitar 15,8 ms
    for (size_t i = 0; i < fixed.size(); i += 13) CHECK_NEAR(fixed.l[i], fixed.r[i], 1e-7);
}

TEST(chorus_stereo_is_mono_safe) {
    Buf mono = noise(96000, 0.3f);
    mono.r = mono.l;
    for (const float width : {0.7f, 1.0f}) {
        const Buf out = run(kChorus, {0.4f, 3.4f, 1.0f, width, 3.0f, 120.0f, 7500.0f}, mono);
        double lr = 0, ll = 0, rr = 0, monoSq = 0;
        for (size_t i = 4800; i < out.size(); ++i) {
            const double l = out.l[i], r = out.r[i], m = 0.5 * (l + r);
            lr += l * r;
            ll += l * l;
            rr += r * r;
            monoSq += m * m;
        }
        const double corr = lr / std::sqrt(ll * rr);
        const double monoLossDb = 10.0 * std::log10(monoSq / (0.5 * (ll + rr)));
        CHECK(corr >= -0.10 && corr <= 0.55);
        CHECK(monoLossDb >= -4.0);
    }
}

TEST(chorus_full_width_decorrelates_channels) {
    Buf mono = noise(96000, 0.3f);
    mono.r = mono.l;
    const Buf out = run(kChorus, {0.8f, 6.0f, 1.0f, 1.0f}, mono);
    double lr = 0, ll = 0, rr = 0;
    for (size_t i = 4800; i < out.size(); ++i) {
        lr += static_cast<double>(out.l[i]) * out.r[i];
        ll += static_cast<double>(out.l[i]) * out.l[i];
        rr += static_cast<double>(out.r[i]) * out.r[i];
    }
    CHECK(lr / std::sqrt(ll * rr) < 0.95);
}

// Chorus: ..., voices, lowCutHz, highCutHz
TEST(chorus_five_voices_keep_level) {
    const Buf in = noise(96000, 0.25f);
    const Buf two = run(kChorus, {0.8f, 4.0f, 1.0f, 1.0f, 2.0f}, in);
    const Buf five = run(kChorus, {0.8f, 4.0f, 1.0f, 1.0f, 5.0f}, in);
    CHECK(std::fabs(db(rms(five.l, 4800, 96000) / rms(two.l, 4800, 96000))) < 2.0);
    double difference = 0;
    for (size_t i = 4800; i < in.size(); ++i) difference = std::max(difference, std::fabs(static_cast<double>(five.l[i]) - two.l[i]));
    CHECK(difference > 0.01);  // jumlah suara benar-benar berpengaruh
}

TEST(chorus_low_cut_removes_bass) {
    const Buf in = sine(96000, 80, 0.3f);
    const Buf full = run(kChorus, {0.8f, 1.0f, 1.0f, 0.0f, 2.0f, 20.0f, 20000.0f}, in);
    const Buf cut = run(kChorus, {0.8f, 1.0f, 1.0f, 0.0f, 2.0f, 800.0f, 20000.0f}, in);
    CHECK(db(rms(cut.l, 48000, 96000) / rms(full.l, 48000, 96000)) <= -18.0);
}

TEST(chorus_voice_change_has_no_click) {
    const Buf in = sine(24000, 220, 0.3f);
    const auto step = [](const std::vector<float>& x) {
        float m = 0;
        for (size_t i = 961; i < x.size(); ++i) m = std::max(m, std::fabs(x[i] - x[i - 1]));
        return m;
    };
    const float limit = 1.5f * std::max(step(run(kChorus, {0.8f, 4.0f, 1.0f, 1.0f, 2.0f}, in).l),
                                        step(run(kChorus, {0.8f, 4.0f, 1.0f, 1.0f, 5.0f}, in).l));
    auto node = make(kChorus, {0.8f, 4.0f, 1.0f, 1.0f, 2.0f});
    const Buf first = run(*node, in);
    float previous = first.l.back();
    for (const float voices : {5.0f, 3.0f, 4.0f}) {
        node->setParam(4, voices);
        const Buf next = run(*node, in);
        float largest = std::fabs(next.l[0] - previous);
        for (size_t i = 1; i < 4800; ++i) largest = std::max(largest, std::fabs(next.l[i] - next.l[i - 1]));
        previous = next.l.back();
        CHECK(largest <= limit);
    }
}

// Flanger: rateHz, depthMs, delayMs, feedback, mix, stereoPhase
TEST(flanger_static_comb) {
    for (const auto& [hz, wanted] : {std::pair<double, bool>{500.0, true}, {1000.0, false}}) {
        const Buf in = sine(96000, hz, 0.3f);
        const Buf out = run(kFlanger, {0.25f, 0.0f, 1.0f, 0.0f, 0.5f, 0.5f}, in);
        const double gain = db(rms(out.l, 48000, 96000) / rms(in.l, 48000, 96000));
        if (wanted) CHECK(gain <= -20.0);  // 1 ms = setengah periode 500 Hz
        else CHECK(std::fabs(gain) <= 0.5);
    }
}

// Phaser: rateHz, depth, feedback, stages, mix, stereoPhase
TEST(phaser_makes_notches) {
    double lowest = 100, highest = -100;
    for (double hz = 100.0; hz <= 8000.0; hz *= 1.06) {
        const Buf in = sine(48000, hz, 0.3f);
        const Buf out = run(kPhaser, {0.5f, 0.0f, 0.4f, 6.0f, 0.5f, 0.5f}, in);
        const double gain = db(rms(out.l, 24000, 48000) / rms(in.l, 24000, 48000));
        lowest = std::min(lowest, gain);
        highest = std::max(highest, gain);
    }
    CHECK(lowest < -12.0);
    CHECK(highest > -1.0);
}

TEST(phaser_and_flanger_mix_zero_is_dry) {
    const Buf in = noise(48000, 0.3f);
    for (const Buf& out : {run(kFlanger, {1.0f, 4.0f, 2.0f, 0.7f, 0.0f, 0.5f}, in), run(kPhaser, {1.0f, 1.0f, 0.7f, 8.0f, 0.0f, 0.5f}, in)}) {
        for (size_t i = 0; i < in.size(); i += 97) {
            CHECK_NEAR(out.l[i], in.l[i], 1e-7);
            CHECK_NEAR(out.r[i], in.r[i], 1e-7);
        }
    }
}

TEST(phaser_stage_change_has_no_click) {
    const Buf in = sine(24000, 220, 0.3f);
    const auto step = [](const std::vector<float>& x) {
        float m = 0;
        for (size_t i = 961; i < x.size(); ++i) m = std::max(m, std::fabs(x[i] - x[i - 1]));
        return m;
    };
    float steady = 0;
    for (const float stages : {2.0f, 4.0f, 10.0f, 12.0f})
        steady = std::max(steady, step(run(kPhaser, {0.5f, 0.0f, 0.4f, stages, 1.0f, 0.5f}, in).l));
    const float limit = 1.5f * steady;
    auto node = make(kPhaser, {0.5f, 0.0f, 0.4f, 2.0f, 1.0f, 0.5f});
    float previous = run(*node, in).l.back();
    for (const float stages : {12.0f, 4.0f, 10.0f}) {
        node->setParam(3, stages);
        const Buf next = run(*node, in);
        float largest = std::fabs(next.l[0] - previous);
        for (size_t i = 1; i < 4800; ++i) largest = std::max(largest, std::fabs(next.l[i] - next.l[i - 1]));
        previous = next.l.back();
        CHECK(largest <= limit);
    }
}

// Vibrato: rateHz, depthCents
TEST(vibrato_depth_matches_cents) {
    const Buf out = run(kVibrato, {5.0f, 50.0f}, sine(96000, 440, 0.3f));
    double previous = -1, highest = -1000, lowest = 1000;
    for (size_t i = 24001; i < out.size(); ++i) {
        if (!(out.l[i - 1] < 0.0f && out.l[i] >= 0.0f)) continue;
        const double at = static_cast<double>(i - 1) + out.l[i - 1] / (out.l[i - 1] - out.l[i]);
        if (previous >= 0) {
            const double cents = 1200.0 * std::log2(48000.0 / (at - previous) / 440.0);
            highest = std::max(highest, cents);
            lowest = std::min(lowest, cents);
        }
        previous = at;
    }
    CHECK_NEAR(highest, 50.0, 8.0);
    CHECK_NEAR(lowest, -50.0, 8.0);
}

TEST(vibrato_slow_and_deep_stays_in_bounds) {
    const Buf in = sine(96000, 440, 0.3f);
    const Buf out = run(kVibrato, {0.1f, 100.0f}, in);
    CHECK(peak(out.l, 0, out.size()) <= 0.32f);
    CHECK(rms(out.l, 48000, 96000) > 0.15);
}

// Bitcrusher: bits, rateHz, mix
TEST(bitcrusher_bits_limits_levels) {
    const Buf out = run(kBitcrusher, {4.0f, 48000.0f, 1.0f}, noise(48000, 0.9f));
    CHECK(std::set<float>(out.l.begin(), out.l.end()).size() <= 17);
    CHECK(std::set<float>(out.l.begin(), out.l.end()).size() > 8);
}

TEST(bitcrusher_rate_holds_samples) {
    const Buf out = run(kBitcrusher, {16.0f, 6000.0f, 1.0f}, noise(8000, 0.5f));
    int off = 0, changes = 0;
    for (size_t i = 1; i < out.size(); ++i) {
        if (out.l[i] == out.l[i - 1]) continue;
        ++changes;
        if (i % 8 != 0) ++off;
    }
    CHECK_EQ(off, 0);
    CHECK(changes > 900);
}

TEST(bitcrusher_mix_zero_is_dry) {
    const Buf in = noise(48000, 0.5f);
    const Buf out = run(kBitcrusher, {2.0f, 500.0f, 0.0f}, in);
    for (size_t i = 0; i < in.size(); i += 97) CHECK_NEAR(out.l[i], in.l[i], 1e-7);
}

// Saturation: ..., type (0 lembut, 1 overdrive, 2 fuzz)
TEST(saturation_overdrive_adds_even_harmonics) {
    const Buf in = sine(96000, 440.0, 0.5f);
    const auto second = [&](float type) {
        const Buf out = run(kSaturation, {12.0f, 20000.0f, 0.0f, 1.0f, type}, in);
        return db(amplitudeAt(out.l, 880.0, 48000, 96000) / amplitudeAt(out.l, 440.0, 48000, 96000));
    };
    CHECK(second(1.0f) > -30.0);
    CHECK(second(0.0f) < -60.0);
}

TEST(saturation_fuzz_is_bounded) {
    const Buf out = run(kSaturation, {36.0f, 20000.0f, 0.0f, 1.0f, 2.0f}, noise(48000, 1.0f));
    CHECK(peak(out.l, 0, 48000) <= 1.5f);
    CHECK(rms(out.l, 4800, 48000) > 0.02);
}

TEST(saturation_type_change_has_no_click) {
    const Buf in = sine(96000, 220.0, 0.1f);
    const auto step = [](const std::vector<float>& x, size_t from) {
        float m = 0;
        for (size_t i = from; i < x.size(); ++i) m = std::max(m, std::fabs(x[i] - x[i - 1]));
        return m;
    };
    float steady = 0;
    for (const float type : {0.0f, 1.0f, 2.0f})
        steady = std::max(steady, step(run(kSaturation, {0.0f, 20000.0f, 0.0f, 1.0f, type}, in).l, 4800));
    auto node = make(kSaturation, {0.0f, 20000.0f, 0.0f, 1.0f, 0.0f});
    Buf out(in.size());
    size_t pos = 0;
    int change = 0;
    const float types[] = {2.0f, 0.0f, 1.0f, 2.0f};
    for (const size_t end : {size_t(24053), size_t(43253), size_t(62453), size_t(81653), in.size()}) {
        const StereoIn si{in.l.data() + pos, in.r.data() + pos};
        for (size_t at = pos; at < end; at += 256) {
            const StereoIn part{si.l + (at - pos), si.r + (at - pos)};
            node->process(&part, 1, StereoOut{out.l.data() + at, out.r.data() + at}, static_cast<int>(std::min<size_t>(256, end - at)));
        }
        pos = end;
        if (change < 4) node->setParam(4, types[change++]);
    }
    CHECK(step(out.l, 4800) <= 1.5f * steady);
}

// Lompatan antarsampel terbesar pada rentang [from, akhir).
static float largestStep(const std::vector<float>& x, size_t from) {
    float m = 0;
    for (size_t i = from; i < x.size(); ++i) m = std::max(m, std::fabs(x[i] - x[i - 1]));
    return m;
}

// Ganti satu parameter saat diputar, lalu kembalikan lompatan terbesar sesudahnya (termasuk di sambungan).
static float stepAfterChange(int type, const std::vector<float>& params, int index, float value, const Buf& in) {
    auto node = make(type, params);
    const Buf first = run(*node, in);
    node->setParam(index, value);
    const Buf second = run(*node, in);
    return std::max(largestStep(second.l, 1), std::fabs(second.l[0] - first.l.back()));
}

// Menurunkan decay tidak boleh membuat lonjakan: energi ekor lama masih beredar. Level tunak setelan baru boleh
// berbeda (damping tidak dikompensasi), tetapi tidak boleh dilampaui.
TEST(decay_down_does_not_swell) {
    const Buf in = noise(4 * 48000, 0.2f);
    const std::vector<std::pair<int, std::vector<float>>> cases = {
        {kReverb, {0.3f, 12.0f, 0.5f, 0.0f, 1.0f, 1.0f}},
        {kShimmer, {0.3f, 12.0f, 0.4f, 0.0f, 0.0f, 1.0f}},
    };
    for (const auto& [type, params] : cases) {
        for (const int stepsOfDrag : {1, 30}) {
            auto node = make(type, params);
            const Buf first = run(*node, in);
            const double before = rms(first.l, 3 * 48000, 4 * 48000);
            double loudest = 0, last = 0;
            float peakAfter = 0;
            size_t offset = 0;
            for (int window = 0; window < 400; ++window) {  // 4 detik dalam potongan 10 ms
                if (window < stepsOfDrag) node->setParam(1, 12.0f - 11.0f * static_cast<float>(window + 1) / stepsOfDrag);
                Buf part(480);
                for (size_t i = 0; i < 480; ++i) {
                    part.l[i] = in.l[(offset + i) % in.size()];
                    part.r[i] = in.r[(offset + i) % in.size()];
                }
                offset += 480;
                const Buf out = run(*node, part);
                peakAfter = std::max(peakAfter, peak(out.l, 0, 480));
                last += rms(out.l, 0, 480);
                if (window % 10 == 9) {
                    loudest = std::max(loudest, last / 10);
                    last = 0;
                }
            }
            std::vector<float> fresh = params;
            fresh[1] = 1.0f;
            const Buf steady = run(type, fresh, in);
            CHECK(db(loudest / std::max(before, rms(steady.l, 3 * 48000, 4 * 48000))) <= 1.0);
        }
    }
}

// Mengembalikan band EQ ke 0 dB tidak boleh mengeluarkan sisa keadaan filter.
TEST(eq_band_back_to_zero_has_no_click) {
    const Buf low = sine(24000, 80.0, 0.25f);
    const Buf mid = sine(24000, 220.0, 0.25f);
    const std::vector<float> eq5Low = {100, 12, 300, 0, 1, 1000, 0, 1, 3500, 0, 1, 8000, 0};
    const std::vector<float> eq5Peak = {100, 0, 220, 12, 1, 1000, 0, 1, 3500, 0, 1, 8000, 0};
    CHECK(stepAfterChange(kEq5, eq5Low, 1, 0.0f, low) <= 1.2f * largestStep(run(kEq5, eq5Low, low).l, 4800));
    CHECK(stepAfterChange(kEq5, eq5Peak, 3, 0.0f, mid) <= 1.2f * largestStep(run(kEq5, eq5Peak, mid).l, 4800));
    const std::vector<float> eq3Low = {150, 12, 320, 0, 1.2f, 6000, 0};
    CHECK(stepAfterChange(kEq3, eq3Low, 1, 0.0f, low) <= 1.2f * largestStep(run(kEq3, eq3Low, low).l, 4800));
}

// Mengubah laju atau waktu tunda tidak boleh membunyikan lonjakan nada.
TEST(vibrato_rate_change_has_no_zip) {
    for (const auto& [hz, from, to, depth] :
         {std::tuple{220.0, 0.1f, 0.5f, 20.0f}, {220.0, 0.1f, 5.0f, 20.0f}, {1000.0, 1.0f, 2.0f, 50.0f}, {1000.0, 5.0f, 0.1f, 50.0f}}) {
        const Buf in = sine(24000, hz, 0.25f);
        const float steady = std::max(largestStep(run(kVibrato, {from, depth}, in).l, 4800),
                                      largestStep(run(kVibrato, {to, depth}, in).l, 4800));
        CHECK(stepAfterChange(kVibrato, {from, depth}, 0, to, in) <= 1.2f * steady);
    }
}

TEST(flanger_delay_change_has_no_zip) {
    const Buf in = sine(24000, 1000.0, 0.25f);
    const float steady = largestStep(run(kFlanger, {0.25f, 0.0f, 10.0f, 0.0f, 1.0f, 0.5f}, in).l, 4800);
    CHECK(stepAfterChange(kFlanger, {0.25f, 0.0f, 10.0f, 0.0f, 1.0f, 0.5f}, 2, 0.2f, in) <= 1.2f * steady);
    CHECK(stepAfterChange(kFlanger, {0.25f, 0.0f, 0.2f, 0.0f, 1.0f, 0.5f}, 2, 10.0f, in) <= 1.2f * steady);
}

// Memilih fuzz tidak boleh membuat rekaman jauh lebih keras daripada jenis lembut.
TEST(saturation_fuzz_level_matches_soft) {
    for (const auto& [amp, allowed] : {std::pair{0.25f, 3.0}, {0.05f, 10.0}}) {
        const Buf in = sine(48000, 440.0, amp);
        const Buf soft = run(kSaturation, {6.0f, 12000.0f, 0.0f, 1.0f, 0.0f}, in);
        const Buf fuzz = run(kSaturation, {6.0f, 12000.0f, 0.0f, 1.0f, 2.0f}, in);
        const double change = db(rms(fuzz.l, 24000, 48000) / rms(soft.l, 24000, 48000));
        CHECK(change <= allowed);
        CHECK(change >= -6.0);
    }
}

// Doubler: delayMs, detuneCents, mix, width
TEST(doubler_places_two_delayed_copies_left_and_right) {
    Buf impulse(9600);
    impulse.l[0] = impulse.r[0] = 1.0f;
    const Buf out = run(kDoubler, {30.0f, 0.0f, 1.0f, 1.0f}, impulse);
    const auto argmax = [](const std::vector<float>& x) {
        size_t best = 0;
        for (size_t i = 1; i < x.size(); ++i)
            if (std::fabs(x[i]) > std::fabs(x[best])) best = i;
        return static_cast<double>(best) / 48.0;  // ms
    };
    CHECK_NEAR(argmax(out.l), 30.0, 2.0);
    CHECK_NEAR(argmax(out.r), 30.0, 2.0);
    CHECK(std::fabs(argmax(out.l) - argmax(out.r)) > 0.5);
    const Buf centered = run(kDoubler, {30.0f, 8.0f, 1.0f, 0.0f}, sine(48000, 440.0, 0.3f));
    for (size_t i = 0; i < centered.size(); i += 97) CHECK_NEAR(centered.l[i], centered.r[i], 1e-7);
}

// Delay: timeMs, feedback, mix, pingPong, lowCutHz, highCutHz, duck
TEST(delay_ping_pong_alternates_sides) {
    Buf impulse(16000);
    impulse.l[0] = impulse.r[0] = 0.5f;
    const Buf out = run(kDelay, {100.0f, 0.5f, 1.0f, 1.0f, 20.0f, 20000.0f, 0.0f}, impulse);
    CHECK_NEAR(out.l[4800], 0.5, 1e-4);
    CHECK_NEAR(out.r[4800], 0.0, 1e-4);
    CHECK_NEAR(out.l[9600], 0.0, 1e-4);
    CHECK_NEAR(out.r[9600], 0.25, 1e-4);
}

TEST(delay_feedback_filters_darken_later_echoes) {
    Buf burst(24000);
    for (size_t i = 0; i < 480; ++i) burst.l[i] = burst.r[i] = 0.5f * static_cast<float>(std::sin(2.0 * kPi * 5000.0 * i / 48000.0));
    const auto ratio = [&](float highCut) {
        const Buf out = run(kDelay, {100.0f, 0.8f, 1.0f, 0.0f, 20.0f, highCut, 0.0f}, burst);
        return rms(out.l, 14400, 14880) / rms(out.l, 4800, 5280);  // ulangan ke-3 terhadap ke-1
    };
    CHECK_NEAR(ratio(20000.0f), 0.64, 0.02);
    CHECK(ratio(1000.0f) < 0.1);
}

TEST(delay_duck_lowers_wet_while_source_is_loud_and_tail_decays) {
    const Buf loud = noise(48000, 0.5f);
    const Buf plain = run(kDelay, {100.0f, 0.5f, 1.0f, 0.0f, 20.0f, 20000.0f, 0.0f}, loud);
    const Buf ducked = run(kDelay, {100.0f, 0.5f, 1.0f, 0.0f, 20.0f, 20000.0f, 1.0f}, loud);
    CHECK(db(rms(ducked.l, 9600, 48000) / rms(plain.l, 9600, 48000)) < -6.0);

    Buf impulse(96000 + 4800);
    impulse.l[0] = 0.5f;
    const Buf tail = run(kDelay, {10.0f, 0.95f, 1.0f, 0.0f, 20.0f, 20000.0f, 0.0f}, impulse);
    CHECK(peak(tail.l, 96000, 100800) < 1e-4f);
}

// Reverb: size, decayS, damping, preDelayMs, width, mix, lowCutHz, highCutHz, duck
namespace {

std::vector<float> reverbParams(float size, float decay, float damping, float preDelay = 0.0f, float width = 1.0f) {
    return {size, decay, damping, preDelay, width, 1.0f, 20.0f, 20000.0f, 0.0f};
}

Buf impulseResponse(const std::vector<float>& params, size_t frames) {
    Buf impulse(frames);
    impulse.l[0] = impulse.r[0] = 1.0f;
    return run(kReverb, params, impulse);
}

// RT60 dari integrasi mundur Schroeder, diekstrapolasi dari rentang -5 sampai -35 dB.
double rt60(const std::vector<float>& x) {
    std::vector<double> e(x.size() + 1, 0.0);
    for (size_t i = x.size(); i-- > 0;) e[i] = e[i + 1] + static_cast<double>(x[i]) * x[i];
    size_t a = 0, b = 0;
    for (size_t i = 0; i < x.size(); ++i) {
        const double level = 10.0 * std::log10(e[i] / e[0] + 1e-30);
        if (a == 0 && level <= -5.0) a = i;
        if (level <= -35.0) {
            b = i;
            break;
        }
    }
    return 2.0 * static_cast<double>(b - a) / 48000.0;
}

size_t firstSound(const std::vector<float>& x) {
    for (size_t i = 0; i < x.size(); ++i)
        if (std::fabs(x[i]) > 1e-6f) return i;
    return x.size();
}

}  // namespace

TEST(reverb_decay_time_matches_setting) {
    for (const float decay : {1.0f, 2.0f, 6.0f}) {
        const Buf ir = impulseResponse(reverbParams(0.5f, decay, 0.0f), static_cast<size_t>((decay * 2.0f) * 48000));
        CHECK_NEAR(rt60(ir.l), decay, 0.25 * decay);
    }
}

TEST(reverb_tail_never_grows_at_maximum_settings) {
    const Buf ir = impulseResponse(reverbParams(1.0f, 12.0f, 0.0f), 12 * 48000);
    double previous = rms(ir.l, 0, 48000);
    CHECK(previous > 0.0);
    for (size_t s = 1; s < 12; ++s) {
        const double now = rms(ir.l, s * 48000, (s + 1) * 48000);
        CHECK(now < previous);
        previous = now;
    }
}

TEST(reverb_damping_shortens_highs) {
    const auto brightness = [](float damping) {
        const Buf ir = impulseResponse(reverbParams(0.5f, 3.0f, damping), 96000);
        std::vector<float> diff(ir.l.size(), 0.0f);
        for (size_t i = 1; i < ir.l.size(); ++i) diff[i] = ir.l[i] - ir.l[i - 1];
        return rms(diff, 48000, 96000) / rms(ir.l, 48000, 96000);
    };
    CHECK(brightness(1.0f) < 0.5 * brightness(0.0f));
}

TEST(reverb_width_and_predelay) {
    const Buf wide = impulseResponse(reverbParams(0.5f, 2.0f, 0.3f), 96000);
    double lr = 0, ll = 0, rr = 0;
    for (size_t i = 4800; i < wide.size(); ++i) {
        lr += static_cast<double>(wide.l[i]) * wide.r[i];
        ll += static_cast<double>(wide.l[i]) * wide.l[i];
        rr += static_cast<double>(wide.r[i]) * wide.r[i];
    }
    CHECK(std::fabs(lr / std::sqrt(ll * rr)) < 0.5);
    const Buf narrow = impulseResponse(reverbParams(0.5f, 2.0f, 0.3f, 0.0f, 0.0f), 48000);
    for (size_t i = 0; i < narrow.size(); i += 97) CHECK_NEAR(narrow.l[i], narrow.r[i], 1e-7);
    const Buf late = impulseResponse(reverbParams(0.5f, 2.0f, 0.3f, 100.0f), 96000);
    CHECK_NEAR(static_cast<double>(firstSound(late.l)) - static_cast<double>(firstSound(wide.l)), 4800.0, 2.0);
}

TEST(reverb_size_change_during_tail_does_not_click) {
    auto node = make(kReverb, reverbParams(0.2f, 4.0f, 0.3f));
    const Buf burst = run(*node, sine(24000, 220.0, 0.3f));
    node->setParam(0, 0.9f);
    const Buf tail = run(*node, Buf(48000));
    float prev = burst.l.back(), jump = 0.0f;
    for (float v : tail.l) {
        jump = std::fmax(jump, std::fabs(v - prev));
        prev = v;
    }
    CHECK(jump < 0.2f);
}

// Pitch (granular) dan Pitch HQ (Signalsmith): semitones, cents, mix
namespace {

// Frekuensi komponen terkuat di sekitar target (dicari ±10% dengan langkah 0,5 Hz).
double strongestNear(const std::vector<float>& x, double target, size_t from, size_t to) {
    double best = 0.0, bestHz = 0.0;
    for (double hz = target * 0.9; hz <= target * 1.1; hz += 0.5) {
        const double a = amplitudeAt(x, hz, from, to);
        if (a > best) {
            best = a;
            bestHz = hz;
        }
    }
    return bestHz;
}

// Korelasi out[i] dengan in[i - delay] di rentang [from, out.size()).
double alignedCorrelation(const std::vector<float>& in, const std::vector<float>& out, size_t delay, size_t from) {
    double xy = 0, xx = 0, yy = 0;
    for (size_t i = from; i < out.size(); ++i) {
        const double x = in[i - delay], y = out[i];
        xy += x * y;
        xx += x * x;
        yy += y * y;
    }
    return xy / std::sqrt(xx * yy + 1e-30);
}

}  // namespace

TEST(pitch_shifts_sine_to_target) {
    for (const int type : {kPitch, kPitchHq}) {
        for (const float semitones : {12.0f, -12.0f, 7.0f}) {
            const Buf out = run(type, {semitones, 0.0f, 1.0f}, sine(96000, 440.0, 0.5f));
            const double target = 440.0 * std::pow(2.0, semitones / 12.0);
            // Spektrum granular berupa garis-garis selebar 1/butir, jadi puncaknya boleh meleset lebih jauh.
            const double tolerance = type == kPitch ? 0.02 : 0.01;
            CHECK_NEAR(strongestNear(out.l, target, 48000, 96000), target, tolerance * target);
            CHECK(rms(out.l, 48000, 96000) > 0.15);
        }
    }
}

TEST(pitch_latency_is_reported) {
    CHECK(make(kPitch, {})->latencyFrames() == 0);
    const int latency = make(kPitchHq, {})->latencyFrames();
    CHECK(latency > 2000);
    CHECK(latency < 12000);
}

TEST(pitch_hq_unison_is_delayed_input) {
    const Buf in = noise(48000, 0.3f);
    auto node = make(kPitchHq, {0.0f, 0.0f, 1.0f});
    const size_t latency = static_cast<size_t>(node->latencyFrames());
    const Buf out = run(*node, in);
    CHECK(alignedCorrelation(in.l, out.l, latency, 24000) > 0.95);
}

TEST(pitch_hq_half_mix_does_not_comb) {
    const Buf in = noise(48000, 0.3f);
    auto node = make(kPitchHq, {0.0f, 0.0f, 0.5f});
    const size_t latency = static_cast<size_t>(node->latencyFrames());
    const Buf out = run(*node, in);
    CHECK(alignedCorrelation(in.l, out.l, latency, 24000) > 0.95);
    CHECK_NEAR(rms(out.l, 24000, 48000), rms(in.l, 24000, 48000), 0.1 * rms(in.l, 24000, 48000));
}

TEST(pitch_change_while_running_stays_bounded) {
    for (const int type : {kPitch, kPitchHq}) {
        auto node = make(type, {0.0f, 0.0f, 1.0f});
        const Buf in = sine(48000, 220.0, 0.3f);
        run(*node, in);
        node->setParam(0, 7.0f);
        const Buf out = run(*node, in);
        float jump = 0.0f;
        for (size_t i = 1; i < out.size(); ++i) jump = std::fmax(jump, std::fabs(out.l[i] - out.l[i - 1]));
        CHECK(jump < 0.1f);
    }
}

// Shimmer: size, decayS, damping, amount, direction, mix, algorithm, duck
namespace {

Buf toneBurst(size_t total) {
    Buf b = sine(total, 440.0, 0.3f);
    for (size_t i = 48000; i < total; ++i) b.l[i] = b.r[i] = 0.0f;
    return b;
}

std::vector<float> shimmerParams(float amount, float direction, float algorithm) {
    return {0.5f, 4.0f, 0.2f, amount, direction, 1.0f, algorithm, 0.0f};
}

}  // namespace

TEST(shimmer_amount_adds_octave_to_tail) {
    for (const float algorithm : {0.0f, 1.0f}) {
        const Buf in = toneBurst(3 * 48000);
        const Buf plain = run(kShimmer, shimmerParams(0.0f, 0.0f, algorithm), in);
        const Buf up = run(kShimmer, shimmerParams(1.0f, 0.0f, algorithm), in);
        const Buf down = run(kShimmer, shimmerParams(1.0f, 1.0f, algorithm), in);
        const Buf both = run(kShimmer, shimmerParams(1.0f, 2.0f, algorithm), in);
        const auto level = [](const Buf& b, double hz) {
            // Cari di ±2% karena pitch granular tidak tepat di satu frekuensi.
            double best = 0.0;
            for (double f = hz * 0.98; f <= hz * 1.02; f += 0.5) best = std::max(best, amplitudeAt(b.l, f, 60000, 108000));
            return best;
        };
        const double reference = level(plain, 440.0);
        std::printf("    algoritma %.0f: 880 %.1f dB, 220 %.1f dB (terhadap 440 tanpa shimmer)\n", algorithm,
                    db(level(up, 880.0) / reference), db(level(down, 220.0) / reference));
        CHECK(level(up, 880.0) > 10.0 * level(plain, 880.0));
        CHECK(level(up, 880.0) > 0.1 * reference);
        CHECK(level(down, 220.0) > 10.0 * level(plain, 220.0));
        CHECK(level(down, 220.0) > 0.1 * reference);
        CHECK(level(both, 880.0) > 0.05 * reference);
        CHECK(level(both, 220.0) > 0.05 * reference);
    }
}

TEST(shimmer_tail_decays_at_maximum_settings) {
    Buf in = noise(31 * 48000, 0.5f);
    for (size_t i = 48000; i < in.size(); ++i) in.l[i] = in.r[i] = 0.0f;
    for (const float algorithm : {0.0f, 1.0f}) {
        for (const float direction : {0.0f, 1.0f, 2.0f}) {
            for (const float size : {0.0f, 1.0f}) {
                const Buf out = run(kShimmer, {size, 12.0f, 0.0f, 1.0f, direction, 1.0f, algorithm, 0.0f}, in);
                const double at5 = rms(out.l, 5 * 48000, 6 * 48000);
                const double at30 = rms(out.l, 30 * 48000, 31 * 48000);
                std::printf("    alg %.0f arah %.0f size %.0f: det5 %.1f dB, det30 %.1f dB, puncak %.2f\n", algorithm, direction, size,
                            db(at5), db(at30), peak(out.l, 0, out.size()));
                CHECK(at30 < 0.5 * at5);
                CHECK(peak(out.l, 0, out.size()) < 2.0f);
                CHECK(peak(out.r, 0, out.size()) < 2.0f);
            }
        }
    }
}

namespace {

// Gergaji 220 Hz selama 2 detik lalu senyap, sepanjang 5 detik.
Buf sawThenSilence() {
    Buf in(5 * 48000);
    for (size_t i = 0; i < 2 * 48000; ++i) {
        const double phase = std::fmod(220.0 * static_cast<double>(i) / 48000.0, 1.0);
        in.l[i] = in.r[i] = 0.3f * static_cast<float>(2.0 * phase - 1.0);
    }
    return in;
}

}  // namespace

TEST(shimmer_low_damping_gives_bright_tail) {
    const Buf in = sawThenSilence();
    const Buf open = run(kShimmer, {0.7f, 8, 0, 1, 0, 1, 0, 0}, in);
    const Buf damped = run(kShimmer, {0.7f, 8, 1, 1, 0, 1, 0, 0}, in);
    const double bright = bandShareDb(open.l, 2 * 48000 + 4800, 4 * 48000, 4000, 16000);
    const double dark = bandShareDb(damped.l, 2 * 48000 + 4800, 4 * 48000, 4000, 16000);
    std::printf("    porsi 4-16 kHz di ekor: %.1f dB (damping 1: %.1f dB)\n", bright, dark);
    CHECK(bright >= -14.0);
    CHECK(bright >= dark + 10.0);
}

TEST(shimmer_high_cut_darkens_wet) {
    const Buf in = sawThenSilence();
    const Buf open = run(kShimmer, {0.7f, 8, 0, 0.5f, 0, 1, 0, 0, 20, 20000}, in);
    const Buf cut = run(kShimmer, {0.7f, 8, 0, 0.5f, 0, 1, 0, 0, 20, 2000}, in);
    const double a = bandShareDb(open.l, 2 * 48000 + 4800, 4 * 48000, 4000, 16000);
    const double b = bandShareDb(cut.l, 2 * 48000 + 4800, 4 * 48000, 4000, 16000);
    std::printf("    high cut: %.1f dB -> %.1f dB\n", a, b);
    CHECK(b <= a - 6.0);  // filter satu kutub, sama dengan delay dan reverb
}

TEST(shimmer_low_cut_removes_bass) {
    const Buf in = sawThenSilence();
    const Buf open = run(kShimmer, {0.7f, 8, 0, 0.5f, 0, 1, 0, 0, 20, 20000}, in);
    const Buf cut = run(kShimmer, {0.7f, 8, 0, 0.5f, 0, 1, 0, 0, 1500, 20000}, in);
    const double a = bandShareDb(open.l, 2 * 48000 + 4800, 4 * 48000, 100, 400);
    const double b = bandShareDb(cut.l, 2 * 48000 + 4800, 4 * 48000, 100, 400);
    std::printf("    low cut: %.1f dB -> %.1f dB\n", a, b);
    CHECK(b <= a - 6.0);
}

TEST(shimmer_interval_shifts_tail) {
    const Buf in = sine(3 * 48000, 220, 0.4f);
    for (const float algorithm : {0.0f, 1.0f}) {
        const auto fifth = [&](float interval) {
            const Buf out = run(kShimmer, {0.7f, 6, 0.2f, 1, 0, 1, algorithm, 0, 20, 20000, interval}, in);
            double best = 0.0;
            for (double f = 329.6 * 0.98; f <= 329.6 * 1.02; f += 0.5) best = std::max(best, amplitudeAt(out.l, f, 96000, 144000));
            return best;
        };
        const double seven = fifth(1), twelve = fifth(2);
        std::printf("    algoritma %.0f: 329,6 Hz interval 7 = %.4f, interval 12 = %.4f\n", algorithm, seven, twelve);
        CHECK(seven > 3.0 * twelve);
    }
}

TEST(shimmer_interval_change_has_no_click) {
    const std::vector<float> params = {0.7f, 6, 0.2f, 1, 0, 1, 0, 0, 20, 20000, 2};
    const Buf in = sine(2 * 48000, 220, 0.4f);
    const auto steepest = [](const Buf& b) {
        float m = 0.0f;
        for (size_t i = 1; i < 9600; ++i) m = std::max(m, std::fabs(b.l[i] - b.l[i - 1]));
        return m;
    };
    auto same = make(kShimmer, params);
    run(*same, in);
    const float plain = steepest(run(*same, in));
    auto changed = make(kShimmer, params);
    run(*changed, in);
    changed->setParam(10, 0.0f);
    const float switched = steepest(run(*changed, in));
    CHECK(switched <= 1.5f * plain);
}

TEST(shimmer_hold_only_mutes_short_notes) {
    const auto octave = [](const Buf& in, float holdOnly, size_t from, size_t to) {
        const Buf out = run(kShimmer, {0.6f, 3, 0.2f, 1, 0, 1, 0, 0, 20, 20000, 2, holdOnly}, in);
        double best = 0.0;
        for (double f = 880.0 * 0.98; f <= 880.0 * 1.02; f += 0.5) best = std::max(best, amplitudeAt(out.l, f, from, to));
        return best;
    };
    Buf shortNotes = sine(3 * 48000, 440, 0.4f);
    for (size_t i = 0; i < shortNotes.size(); ++i)
        if (i % 12000 >= 4800) shortNotes.l[i] = shortNotes.r[i] = 0.0f;
    const Buf held = sine(3 * 48000, 440, 0.4f);
    const double shortOpen = octave(shortNotes, 0, 48000, 144000), shortGated = octave(shortNotes, 1, 48000, 144000);
    const double heldOpen = octave(held, 0, 96000, 144000), heldGated = octave(held, 1, 96000, 144000);
    std::printf("    pendek %.3f, ditahan %.3f (dibanding tanpa gate)\n", shortGated / shortOpen, heldGated / heldOpen);
    CHECK(shortGated < 0.25 * shortOpen);
    CHECK(heldGated >= 0.7 * heldOpen);
}

// Pindah dari low-pass ke band-pass tidak boleh sempat meloloskan high-pass.
TEST(filter_mode_change_does_not_pass_through_high_pass) {
    const Buf in = sine(19200, 8000.0, 0.5f);
    auto node = make(kFilter, {0.0f, 500.0f, 0.707f, 0.5f, 0.0f});
    Buf out(in.size());
    for (size_t pos = 0; pos < in.size(); pos += 480) {
        if (pos == 4800) node->setParam(0, 2.0f);
        const StereoIn si{in.l.data() + pos, in.r.data() + pos};
        node->process(&si, 1, StereoOut{out.l.data() + pos, out.r.data() + pos}, 480);
    }
    CHECK(peak(out.l, 4800, 5760) < 2.0f * peak(out.l, 9600, 19200));
}

// Umpan balik tinggi pada frekuensi resonansinya dibatasi lunak, sama seperti wet reverb (paling tinggi 1,98).
TEST(flanger_and_phaser_resonance_is_bounded) {
    const Buf in = sine(48000, 1000.0, 0.8f);
    const Buf flanged = run(kFlanger, {0.05f, 0.0f, 1.0f, 0.9f, 1.0f, 0.0f}, in);
    CHECK(peak(flanged.l, 0, flanged.size()) <= 2.0f);
    for (const double hz : {200.0, 400.0, 700.0, 1000.0, 1500.0, 2500.0}) {
        const Buf out = run(kPhaser, {0.05f, 0.0f, 0.9f, 12.0f, 1.0f, 0.0f}, sine(48000, hz, 0.8f));
        CHECK(peak(out.l, 0, out.size()) <= 2.0f);
    }
    // Di bawah 1,0 pembatasnya tidak mengubah apa pun: flanger tetap linear pada level normal.
    const Buf small = run(kFlanger, {0.05f, 0.0f, 1.0f, 0.9f, 1.0f, 0.0f}, sine(48000, 1000.0, 0.02f));
    const Buf half = run(kFlanger, {0.05f, 0.0f, 1.0f, 0.9f, 1.0f, 0.0f}, sine(48000, 1000.0, 0.01f));
    CHECK_NEAR(peak(small.l, 24000, 48000), 2.0f * peak(half.l, 24000, 48000), 1e-4);
}

// Vibrato menunda sinyal 2 sampel; dilaporkan sebagai latensi supaya cabang kering di graf ikut disejajarkan.
TEST(vibrato_reports_its_fixed_delay_as_latency) {
    auto node = make(kVibrato, {5.0f, 0.0f});
    CHECK_EQ(node->latencyFrames(), 2);
    const Buf in = noise(4800, 0.3f);
    const Buf out = run(*node, in);
    for (size_t i = 0; i + 2 < in.size(); ++i)
        if (std::fabs(out.l[i + 2] - in.l[i]) > 1e-6f) {
            CHECK_NEAR(out.l[i + 2], in.l[i], 1e-6);
            break;
        }
}

// Ekor yang meluruh tidak boleh jadi angka denormal di thread tanpa flush-to-zero.
TEST(delay_tail_leaves_no_denormals) {
    Buf in(3 * 48000);
    in.l[0] = in.r[0] = 0.5f;
    const Buf out = run(kDelay, {10.0f, 0.35f, 1.0f}, in);
    int denormal = 0;
    for (size_t i = 0; i < out.size(); ++i)
        if (std::fpclassify(out.l[i]) == FP_SUBNORMAL || std::fpclassify(out.r[i]) == FP_SUBNORMAL) ++denormal;
    CHECK_EQ(denormal, 0);
}

TEST(pitch_zero_mix_preserves_dry_and_returns_to_the_same_wet_signal) {
    auto dry = make(kPitch, {7, 0, 0});
    auto wet = make(kPitch, {7, 0, 1});
    const auto input = noise(5317, 0.8f);
    const auto output = run(*dry, input, 73);
    CHECK(output.l == input.l && output.r == input.r);
    run(*wet, input, 73);
    SmoothedValue mix;
    mix.reset(0.0f);
    for (float target : {1.0f, 0.0f, 0.45f}) {
        dry->setParam(2, target);
        mix.setTarget(target);
        const auto actual = run(*dry, input, 73);
        const auto shifted = run(*wet, input, 73);
        for (size_t i = 0; i < input.size(); ++i) {
            const float m = mix.next();
            CHECK(actual.l[i] == input.l[i] * (1.0f - m) + shifted.l[i] * m);
            CHECK(actual.r[i] == input.r[i] * (1.0f - m) + shifted.r[i] * m);
        }
    }
}
