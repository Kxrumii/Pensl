// Reverb untuk node Pendar: pantulan awal yang menanjak sampai sekitar 150 ms, lalu FDN 8 jalur bermodulasi.
// Waktu bunyi pertama, RT60 per pita, dan level berasal dari pengukuran (Riset 09). Keluaran hanya wet.
#pragma once

#include <algorithm>
#include <array>
#include <cmath>

#include "../core/constants.h"
#include "../core/smoothed_value.h"
#include "biquad.h"
#include "frac_delay.h"
#include "lfo.h"

namespace engine {

class PendarReverb {
public:
    PendarReverb() { set(8.0f, 0.7f); }

    // Mengalokasikan memori (bukan thread audio).
    void prepare() {
        for (auto& line : lines_) line.prepare(kMaxLineFrames);
        for (int c = 0; c < 2; ++c) {
            for (int k = 0; k < kDiffusers; ++k) diffusers_[c][k].prepare(kDiffuserLengths[c][k]);
            spread_[c].prepare(kMaxSpreadFrames);
            dip_[c].set(makePeaking(static_cast<double>(kSampleRate), 300.0, -2.5, 1.2));
        }
        reset();
    }

    // Membersihkan ekor dan memasang nilai set() terakhir tanpa ramp.
    void reset() {
        for (auto& line : lines_) line.reset();
        for (auto& channel : diffusers_)
            for (auto& d : channel) d.reset();
        for (auto& s : spread_) s.reset();
        for (auto& f : dip_) f.reset();
        for (int i = 0; i < kLines; ++i) {
            gain_[i].reset(gain_[i].target());
            highGain_[i].reset(highGain_[i].target());
            phase_[i] = static_cast<double>(i) / kLines;
            mod_[i] = kModFrames * fastSin(static_cast<float>(phase_[i]));
            modSlope_[i] = 0.0f;
        }
        modStep_ = 0;
        lowpass_.fill(0.0f);
        allpass_.fill(0.0f);
        cut_.fill(0.0f);
    }

    // tailS = panjang ekor (kira-kira RT60) dalam detik, bright 0..1 = panjang ekor frekuensi tinggi.
    // Aman dipanggil di thread audio.
    void set(float tailS, float bright) {
        if (tailS == tail_ && bright == bright_) return;
        tail_ = tailS;
        bright_ = bright;
        const float dark = 1.0f - bright;
        const float faster = 1.0f + 16.0f * std::pow(dark, 2.3f);  // frekuensi tinggi meluruh sekian kali lebih cepat
        for (int i = 0; i < kLines; ++i) {
            const float passes = static_cast<float>(kLengths[i]) / (kRtScale * tailS * static_cast<float>(kSampleRate));
            gain_[i].setTarget(std::pow(10.0f, -3.0f * passes));
            highGain_[i].setTarget(std::pow(10.0f, -3.0f * passes * faster));
        }
    }

    void tick(float inL, float inR, float& outL, float& outR) {
        const std::array<float, 2> in = {inL, inR};
        std::array<float, 2> early{}, late{};
        for (int c = 0; c < 2; ++c) {
            cut_[c] = flush(cut_[c] + kLowCutCoefficient * (in[c] - cut_[c]));
            float x = static_cast<float>(dip_[c].process(in[c] - cut_[c]));
            for (int k = 0; k < kDiffusers; ++k) {
                FracDelay& d = diffusers_[c][k];
                // Allpass Schroeder; baca n - 1 sebelum write = tunda n sampel.
                const float delayed = d.readWhole(kDiffuserLengths[c][k] - 1);
                const float v = flush(x + kDiffusion * delayed);
                d.write(v);
                x = delayed - kDiffusion * v;
            }
            spread_[c].write(x);
            for (size_t t = 0; t < kEarlyFrames[c].size(); ++t)
                early[c] += kEarlyGain[t] * spread_[c].readWhole(kEarlyFrames[c][t]);
            late[c] = spread_[c].readWhole(kLateFrames);
        }

        if (modStep_ == 0) updateModulation();
        modStep_ = (modStep_ + 1) % kModPeriod;

        std::array<float, kLines> s;
        for (int i = 0; i < kLines; ++i) {
            mod_[i] += modSlope_[i];
            // Interpolasi allpass: seluruh frekuensi lolos sama kuat, jadi panjang ekor tidak bergantung modulasi.
            const float delay = static_cast<float>(kLengths[i]) + mod_[i] - 1.0f;
            const int whole = static_cast<int>(delay - 0.5f);
            const float frac = delay - static_cast<float>(whole);  // 0,5..1,5
            const float a = (1.0f - frac) / (1.0f + frac);
            const float raw =
                flush(a * (lines_[i].readWhole(whole) - allpass_[i]) + lines_[i].readWhole(whole + 1));
            allpass_[i] = raw;
            lowpass_[i] = flush(lowpass_[i] + kDampCoefficient * (raw - lowpass_[i]));
            const float high = highGain_[i].next();
            s[i] = high * raw + (gain_[i].next() - high) * lowpass_[i];
        }

        outL = kOutputGain * (kEarlyLevel * early[0] + s[0] - s[1] + s[2] - s[3] + s[4] - s[5] + s[6] - s[7]);
        outR = kOutputGain * (kEarlyLevel * early[1] + s[0] + s[1] - s[2] - s[3] + s[4] + s[5] - s[6] - s[7]);

        // Hadamard cepat 8x8, dinormalkan supaya energi tidak bertambah.
        for (int step = 1; step < kLines; step *= 2) {
            for (int i = 0; i < kLines; i += 2 * step) {
                for (int j = i; j < i + step; ++j) {
                    const float a = s[j], b = s[j + step];
                    s[j] = a + b;
                    s[j + step] = a - b;
                }
            }
        }
        for (int i = 0; i < kLines; ++i) lines_[i].write(flush(s[i] * 0.35355339f + kInputGain * late[i % 2]));
    }

private:
    static constexpr int kLines = 8;
    static constexpr int kDiffusers = 4;
    static constexpr int kModPeriod = 32;
    static constexpr float kDiffusion = 0.6f;
    // Bilangan prima supaya gema tidak menumpuk di titik yang sama.
    static constexpr std::array<int, kLines> kLengths = {1433, 1601, 1867, 2053, 2251, 2399, 2617, 2797};
    static constexpr std::array<std::array<int, kDiffusers>, 2> kDiffuserLengths = {{{149, 211, 367, 557},
                                                                                     {163, 227, 383, 541}}};
    // Pantulan awal pada sekitar 7..100 ms, berbeda di kiri dan kanan.
    static constexpr std::array<std::array<int, 6>, 2> kEarlyFrames = {{{336, 821, 1399, 2251, 3413, 4663},
                                                                        {367, 907, 1493, 2069, 3511, 4861}}};
    static constexpr std::array<float, 6> kEarlyGain = {0.5f, -0.7f, 0.65f, -0.6f, 0.75f, -0.8f};
    static constexpr int kLateFrames = 100 * kSampleRate / 1000;
    static constexpr int kMaxSpreadFrames = 4900;  // tap pantulan awal terjauh 4861
    static constexpr int kMaxLineFrames = 3000;
    static constexpr float kModFrames = 7.0f;
    static constexpr float kRtScale = 1.03f;
    static constexpr float kInputGain = 0.3f;
    static constexpr float kOutputGain = 0.355f;
    static constexpr float kEarlyLevel = 0.35f;
    static constexpr float kDampCoefficient = 0.513f;    // satu kutub 5,5 kHz pada 48 kHz
    static constexpr float kLowCutCoefficient = 0.0131f;  // satu kutub 100 Hz pada 48 kHz

    static float flush(float v) { return std::fabs(v) < 1e-20f ? 0.0f : v; }

    // Modulasi dihitung tiap kModPeriod sampel lalu disambung lurus.
    void updateModulation() {
        for (int i = 0; i < kLines; ++i) {
            phase_[i] += kModPeriod * (0.55 + 0.09 * i) / kSampleRate;
            if (phase_[i] >= 1.0) phase_[i] -= 1.0;
            const float target = kModFrames * fastSin(static_cast<float>(phase_[i]));
            modSlope_[i] = (target - mod_[i]) / static_cast<float>(kModPeriod);
        }
    }

    std::array<FracDelay, kLines> lines_;
    std::array<std::array<FracDelay, kDiffusers>, 2> diffusers_;
    std::array<FracDelay, 2> spread_;
    std::array<Biquad, 2> dip_;  // meredam sedikit sekitar 300 Hz
    std::array<SmoothedValue, kLines> gain_, highGain_;
    float tail_ = -1.0f, bright_ = -1.0f;
    std::array<float, kLines> lowpass_{}, allpass_{}, mod_{}, modSlope_{};
    std::array<float, 2> cut_{};
    std::array<double, kLines> phase_{};
    int modStep_ = 0;
};

}  // namespace engine
