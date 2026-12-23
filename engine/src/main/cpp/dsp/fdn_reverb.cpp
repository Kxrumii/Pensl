#include "fdn_reverb.h"

#include <algorithm>
#include <cmath>

#include "../core/constants.h"
#include "lfo.h"

namespace engine {
namespace {

// Panjang dasar dalam sampel, semuanya bilangan prima supaya gema tidak menumpuk di titik yang sama.
constexpr std::array<int, 8> kLengths = {1433, 1601, 1867, 2053, 2251, 2399, 2617, 2797};
constexpr std::array<int, 4> kDiffuserLengths[2] = {{149, 211, 367, 557}, {163, 227, 383, 541}};
constexpr float kDiffusion = 0.6f;
constexpr int kMaxLineFrames = 5000;
constexpr int kSizeRampFrames = kSampleRate / 5;
constexpr float kModFrames = 6.0f;
constexpr float kInputGain = 0.3f;
constexpr float kOutputGain = 0.35f;
constexpr float kMakeup = 6.3f;
constexpr float kMeanLength = 2128.0f;

float flush(float v) { return std::fabs(v) < 1e-20f ? 0.0f : v; }

}  // namespace

FdnReverb::FdnReverb() { set(0.5f, 2.0f, 0.5f); }

void FdnReverb::prepare() {
    for (auto& line : lines_) line.prepare(kMaxLineFrames);
    for (int c = 0; c < 2; ++c)
        for (int k = 0; k < kDiffusers; ++k) diffusers_[c][k].prepare(kDiffuserLengths[c][k]);
    reset();
}

void FdnReverb::reset() {
    for (auto& line : lines_) line.reset();
    for (auto& channel : diffusers_)
        for (auto& d : channel) d.reset();
    for (int i = 0; i < kLines; ++i) {
        length_[i].reset(length_[i].target());
        gain_[i].reset(gain_[i].target());
        phase_[i] = static_cast<double>(i) / kLines;
        mod_[i] = kModFrames * fastSin(static_cast<float>(phase_[i]));
        modSlope_[i] = 0.0f;
    }
    modStep_ = 0;
    damp_.reset(damp_.target());
    energy_ = energyTarget_;
    updateLevels();
    lowpass_.fill(0.0f);
}

void FdnReverb::set(float size, float decayS, float damping) {
    const float scale = 0.3f + 1.4f * size;
    for (int i = 0; i < kLines; ++i) {
        const float length = static_cast<float>(kLengths[i]) * scale;
        const float gain = std::pow(10.0f, -3.0f * length / (decayS * static_cast<float>(kSampleRate)));
        if (length != length_[i].target()) length_[i].setTarget(length, kSizeRampFrames);
        if (gain != gain_[i].target()) gain_[i].setTarget(gain);
    }
    damp_.setTarget(0.7f * damping);
    // Energi ekor sebanding dengan 1 / (1 - g^2), g = gain satu putaran pada panjang jalur rata-rata.
    const float g = std::pow(10.0f, -3.0f * kMeanLength * scale / (decayS * static_cast<float>(kSampleRate)));
    energyTarget_ = 1.0 / (1.0 - static_cast<double>(g) * g);
    // Energi turun 60 dB (faktor 1e-6) dalam decayS.
    follow_ = 1.0 - std::pow(10.0, -6.0 / (static_cast<double>(decayS) * kSampleRate));
}

void FdnReverb::updateLevels() {
    const double loss = 1.0 / energy_;  // 1 - g^2
    makeup_ = kMakeup * static_cast<float>(std::sqrt(loss));
    loss_ = 1.0f - static_cast<float>(std::sqrt(std::max(0.0, 1.0 - loss)));
}

// Modulasi dihitung tiap kModPeriod sampel lalu disambung lurus; LFO-nya jauh di bawah 1 Hz.
void FdnReverb::updateModulation() {
    for (int i = 0; i < kLines; ++i) {
        phase_[i] += kModPeriod * (0.11 + 0.053 * i) / kSampleRate;
        if (phase_[i] >= 1.0) phase_[i] -= 1.0;
        const float target = kModFrames * fastSin(static_cast<float>(phase_[i]));
        modSlope_[i] = (target - mod_[i]) / static_cast<float>(kModPeriod);
    }
}

void FdnReverb::tick(float inL, float inR, float& outL, float& outR) {
    std::array<float, 2> in = {inL, inR};
    for (int c = 0; c < 2; ++c) {
        for (int k = 0; k < kDiffusers; ++k) {
            FracDelay& d = diffusers_[c][k];
            // Allpass Schroeder; baca n - 1 sebelum write = tunda n sampel.
            const float delayed = d.readWhole(kDiffuserLengths[c][k] - 1);
            const float v = flush(in[c] + kDiffusion * delayed);
            d.write(v);
            in[c] = delayed - kDiffusion * v;
        }
    }

    const float damp = damp_.next();
    if (modStep_ == 0) updateModulation();
    modStep_ = (modStep_ + 1) % kModPeriod;

    std::array<float, kLines> s;
    for (int i = 0; i < kLines; ++i) {
        mod_[i] += modSlope_[i];
        const float raw = lines_[i].readCubic(length_[i].next() + mod_[i] - 1.0f);
        lowpass_[i] = flush(raw + damp * (lowpass_[i] - raw));
        s[i] = lowpass_[i] * gain_[i].next();
    }

    outL = kOutputGain * (s[0] - s[1] + s[2] - s[3] + s[4] - s[5] + s[6] - s[7]);
    outR = kOutputGain * (s[0] + s[1] - s[2] - s[3] + s[4] + s[5] - s[6] - s[7]);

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
    for (int i = 0; i < kLines; ++i) lines_[i].write(flush(s[i] * 0.35355339f + kInputGain * in[i % 2]));
}

}  // namespace engine
