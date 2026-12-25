// Reverb untuk node Shimmer: pantulan awal (~7..101 ms, ramah mono), empat allpass diffuser, lalu FDN 8 jalur
// Hadamard bermodulasi dengan interpolasi enam titik Lagrange. Mendukung skala ukuran ruang (size 0..1),
// RT60 per pita (damping 0..1), serta pelacakan energi makeup agar menurunkan decay tidak melonjak.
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

class ShimmerReverb {
public:
    ShimmerReverb() { set(0.7f, 4.0f, 0.4f); }

    // Mengalokasikan memori (bukan thread audio).
    void prepare() {
        for (auto& line : lines_) line.prepare(kMaxLineFrames);
        for (int c = 0; c < 2; ++c) {
            for (int k = 0; k < kDiffusers; ++k) diffusers_[c][k].prepare(kDiffuserLengths[c][k]);
            spread_[c].prepare(kMaxSpreadFrames);
            // Merapikan low-mid di pintu masuk agar ekor vokal lebih bersih dan lapang.
            dip_[c][0].set(makePeaking(static_cast<double>(kSampleRate), 320.0, -3.5, 1.4));
            dip_[c][1].set(makePeaking(static_cast<double>(kSampleRate), 750.0, -2.8, 0.9));
        }
        reset();
    }

    // Membersihkan ekor dan memasang nilai set() terakhir tanpa ramp.
    void reset() {
        for (auto& line : lines_) line.reset();
        for (auto& channel : diffusers_)
            for (auto& d : channel) d.reset();
        for (auto& s : spread_) s.reset();
        for (auto& channel : dip_)
            for (auto& f : channel) f.reset();
        for (int i = 0; i < kLines; ++i) {
            length_[i].reset(length_[i].target());
            gain_[i].reset(gain_[i].target());
            highGain_[i].reset(highGain_[i].target());
            phase_[i] = static_cast<double>(i) / kLines;
            mod_[i] = kModFrames * fastSin(static_cast<float>(phase_[i]));
            modSlope_[i] = 0.0f;
        }
        scale_.reset(scale_.target());
        modStep_ = 0;
        lowpass_.fill(0.0f);
        cut_.fill(0.0f);
        energy_ = energyTarget_;
        cachedScale_ = -1.0f;
        updateMakeup();
    }

    // size 0..1 (0.8 = skala 1.0 acuan), decayS = RT60 dalam detik, damping 0..1 (0 = terang).
    // Aman dipanggil di thread audio.
    void set(float size, float decayS, float damping) {
        if (size == size_ && decayS == decay_ && damping == damping_) return;
        size_ = size;
        decay_ = decayS;
        damping_ = damping;
        const float scale = 0.55f + 0.5625f * size;
        scale_.setTarget(scale);
        const float faster = 1.0f + 16.0f * std::pow(damping, 2.3f);
        double avgG = 0.0;
        double avgLen = 0.0;
        for (int i = 0; i < kLines; ++i) {
            const float len = static_cast<float>(kLengths[i]) * scale;
            length_[i].setTarget(len);
            const float passes = len / (kRtScale * decayS * static_cast<float>(kSampleRate));
            const float g = std::pow(10.0f, -3.0f * passes);
            gain_[i].setTarget(g);
            highGain_[i].setTarget(std::pow(10.0f, -3.0f * passes * faster));
            avgG += g;
            avgLen += len;
        }
        avgG /= kLines;
        avgLen /= kLines;
        loss_ = static_cast<float>(1.0 - avgG);
        energyTarget_ = 1.0 / std::max(1.0 - avgG * avgG, 1e-4);
        follow_ = std::clamp((1.0 - avgG * avgG) / std::max(avgLen, 1.0), 1e-6, 1.0);
        if (makeup_ == 0.0f) {
            energy_ = energyTarget_;
            updateMakeup();
        }
    }

    // Penguat supaya wet sebanding dengan sumber di semua size dan decay; bergeser secepat energi ekor
    // yang beredar sehingga menurunkan decay tidak memicu lonjakan level.
    float makeup() {
        if (energy_ != energyTarget_) {
            energy_ += follow_ * (energyTarget_ - energy_);
            if (std::fabs(energyTarget_ - energy_) <= 1e-6 * energyTarget_) energy_ = energyTarget_;
            updateMakeup();
        }
        return makeup_;
    }

    // Penguatan jalur feed eksternal pada amount 0..1; sebanding 1 - g agar tetap stabil di decay panjang.
    float feedGain(float amount) const { return amount * kFeedGain * loss_; }

    void tick(float inL, float inR, float& outL, float& outR) {
        const float scale = scale_.next();
        if (scale != cachedScale_) {
            cachedScale_ = scale;
            for (int c = 0; c < 2; ++c) {
                for (size_t t = 0; t < kEarlyFrames[c].size(); ++t) {
                    earlyTaps_[c][t] = std::clamp(
                        static_cast<int>(std::lround(kEarlyFrames[c][t] * scale)), 1, kMaxSpreadFrames - 1);
                }
            }
            lateTap_ = std::clamp(static_cast<int>(std::lround(kLateFrames * scale)), 1, kMaxSpreadFrames - 1);
        }
        const std::array<float, 2> in = {inL, inR};
        std::array<float, 2> early{}, late{};
        for (int c = 0; c < 2; ++c) {
            cut_[c] = flush(cut_[c] + kLowCutCoefficient * (in[c] - cut_[c]));
            float x = static_cast<float>(dip_[c][1].process(dip_[c][0].process(in[c] - cut_[c])));
            for (int k = 0; k < kDiffusers; ++k) {
                FracDelay& d = diffusers_[c][k];
                const float delayed = d.readWhole(kDiffuserLengths[c][k] - 1);
                const float v = flush(x + kDiffusion * delayed);
                d.write(v);
                x = delayed - kDiffusion * v;
            }
            spread_[c].write(x);
            for (size_t t = 0; t < kEarlyFrames[c].size(); ++t) {
                early[c] += kEarlyGain[c][t] * spread_[c].readWhole(earlyTaps_[c][t]);
            }
            late[c] = spread_[c].readWhole(lateTap_);
        }

        if (modStep_ == 0) updateModulation();
        modStep_ = (modStep_ + 1) % kModPeriod;

        std::array<float, kLines> s;
        for (int i = 0; i < kLines; ++i) {
            mod_[i] += modSlope_[i];
            const float raw = lines_[i].readSixPoint(length_[i].next() + mod_[i] - 1.0f);
            lowpass_[i] = flush(lowpass_[i] + kDampCoefficient * (raw - lowpass_[i]));
            const float high = highGain_[i].next();
            s[i] = high * raw + (gain_[i].next() - high) * lowpass_[i];
        }

        // Pasangan baris Hadamard ortogonal yang seimbang antara indeks genap (L) dan ganjil (R).
        outL = kOutputGain * (kEarlyLevel * early[0] + s[0] + s[1] - s[2] - s[3] + s[4] + s[5] - s[6] - s[7]);
        outR = kOutputGain * (kEarlyLevel * early[1] + s[0] + s[1] + s[2] + s[3] - s[4] - s[5] - s[6] - s[7]);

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
        for (int i = 0; i < kLines; ++i) {
            lines_[i].write(flush(s[i] * 0.35355339f + kInputGain * late[i % 2]));
        }
    }

private:
    static constexpr int kLines = 8;
    static constexpr int kDiffusers = 4;
    static constexpr int kModPeriod = 32;
    static constexpr float kDiffusion = 0.6f;
    static constexpr float kFeedGain = 4.2f;
    static constexpr std::array<int, kLines> kLengths = {1433, 1601, 1867, 2053, 2251, 2399, 2617, 2797};
    static constexpr std::array<std::array<int, kDiffusers>, 2> kDiffuserLengths = {{{149, 211, 367, 557},
                                                                                     {163, 227, 383, 541}}};
    // Pantulan awal dipisah waktunya antar kanal (7..101 ms) dan bertanda ramah mono.
    static constexpr std::array<std::array<int, 6>, 2> kEarlyFrames = {{{336, 907, 1399, 2251, 3413, 4663},
                                                                        {521, 1103, 1699, 2593, 3761, 4861}}};
    static constexpr std::array<std::array<float, 6>, 2> kEarlyGain = {{{0.55f, 0.65f, -0.55f, 0.60f, -0.60f, 0.70f},
                                                                        {0.55f, -0.55f, 0.65f, 0.60f, 0.65f, -0.55f}}};
    static constexpr int kLateFrames = 100 * kSampleRate / 1000;
    static constexpr int kMaxSpreadFrames = 5600;
    static constexpr int kMaxLineFrames = 3200;
    static constexpr float kModFrames = 7.0f;
    static constexpr float kRtScale = 1.03f;
    static constexpr float kInputGain = 0.3f;
    static constexpr float kOutputGain = 0.38f;
    static constexpr float kEarlyLevel = 0.35f;
    static constexpr float kDampCoefficient = 0.513f;   // satu kutub 5,5 kHz pada 48 kHz
    static constexpr float kLowCutCoefficient = 0.0131f;  // satu kutub 100 Hz pada 48 kHz

    static float flush(float v) { return std::fabs(v) < 1e-20f ? 0.0f : v; }

    void updateMakeup() {
        // Kalibrasi ~1.0 pada decay 8 s (setara PendarReverb) dan tetap stabil lintas decay pendek..panjang.
        makeup_ = static_cast<float>(std::clamp(5.4 / std::sqrt(energy_), 0.40, 2.5));
    }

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
    std::array<std::array<Biquad, 2>, 2> dip_;
    std::array<SmoothedValue, kLines> length_, gain_, highGain_;
    SmoothedValue scale_;
    float size_ = -1.0f, decay_ = -1.0f, damping_ = -1.0f;
    float cachedScale_ = -1.0f;
    std::array<std::array<int, 6>, 2> earlyTaps_{};
    int lateTap_ = 1;
    double energy_ = 1.0, energyTarget_ = 1.0, follow_ = 1.0;
    float makeup_ = 0.0f, loss_ = 0.0f;
    std::array<float, kLines> lowpass_{}, mod_{}, modSlope_{};
    std::array<float, 2> cut_{};
    std::array<double, kLines> phase_{};
    int modStep_ = 0;
};

}  // namespace engine
