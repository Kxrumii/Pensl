// Pembatas rentang frekuensi sinyal wet: high-pass dan low-pass satu kutub per kanal.
// Pada nilai ujung (20 Hz dan 20000 Hz) filternya dilewati.
#pragma once

#include <cmath>

#include "../core/constants.h"

namespace engine {

class WetBand {
public:
    void reset() { lowL_ = lowR_ = highL_ = highR_ = 0.0f; }

    void process(float& l, float& r, float lowCutHz, float highCutHz) {
        if (lowCutHz > 20.5f) {
            const float c = coefficient(lowCutHz);
            l -= lowPass(l, lowL_, c);
            r -= lowPass(r, lowR_, c);
        }
        if (highCutHz < 19999.0f) {
            const float c = coefficient(highCutHz);
            l = lowPass(l, highL_, c);
            r = lowPass(r, highR_, c);
        }
    }

private:
    static float coefficient(float hz) { return 1.0f - std::exp(-6.2831853f * hz / static_cast<float>(kSampleRate)); }
    static float lowPass(float x, float& state, float c) {
        state += c * (x - state);
        if (std::fabs(state) < 1e-20f) state = 0.0f;
        return state;
    }

    float lowL_ = 0.0f, lowR_ = 0.0f, highL_ = 0.0f, highR_ = 0.0f;
};

}  // namespace engine
