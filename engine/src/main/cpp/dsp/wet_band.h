// Pembatas rentang frekuensi sinyal wet: high-pass dan low-pass satu kutub per kanal.
// Di dekat ujung rentang (20 Hz dan 20000 Hz) pengaruhnya dilebur ke nol, sehingga mematikan filter tidak
// berbunyi klik. Pada rentang penuh filternya tidak dihitung; saat aktif lagi keadaannya diisi ulang supaya
// suara lama tidak keluar.
#pragma once

#include <algorithm>
#include <cmath>

#include "../core/constants.h"

namespace engine {

class WetBand {
public:
    void reset() {
        lowL_ = lowR_ = highL_ = highR_ = 0.0f;
        idle_ = false;
    }

    void process(float& l, float& r, float lowCutHz, float highCutHz) {
        if (lowCutHz <= 20.0f && highCutHz >= 20000.0f) {
            idle_ = true;
            return;
        }
        if (idle_) {
            idle_ = false;
            lowL_ = lowR_ = 0.0f;
            highL_ = l;
            highR_ = r;
        }
        if (lowCutHz != lowHz_) {
            lowHz_ = lowCutHz;
            lowCoefficient_ = coefficient(lowCutHz);
        }
        if (highCutHz != highHz_) {
            highHz_ = highCutHz;
            highCoefficient_ = coefficient(highCutHz);
        }
        const float lowWeight = std::min(std::max((lowCutHz - 20.0f) / 10.0f, 0.0f), 1.0f);
        l -= lowWeight * lowPass(l, lowL_, lowCoefficient_);
        r -= lowWeight * lowPass(r, lowR_, lowCoefficient_);
        const float highWeight = std::min(std::max((20000.0f - highCutHz) / 1000.0f, 0.0f), 1.0f);
        l += highWeight * (lowPass(l, highL_, highCoefficient_) - l);
        r += highWeight * (lowPass(r, highR_, highCoefficient_) - r);
    }

private:
    static float coefficient(float hz) { return 1.0f - std::exp(-6.2831853f * hz / static_cast<float>(kSampleRate)); }
    static float lowPass(float x, float& state, float c) {
        state += c * (x - state);
        if (std::fabs(state) < 1e-20f) state = 0.0f;
        return state;
    }

    bool idle_ = false;
    float lowHz_ = -1.0f, highHz_ = -1.0f;
    float lowCoefficient_ = 0.0f, highCoefficient_ = 0.0f;
    float lowL_ = 0.0f, lowR_ = 0.0f, highL_ = 0.0f, highR_ = 0.0f;
};

}  // namespace engine
