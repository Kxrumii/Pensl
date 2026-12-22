#include "granular_pitch.h"

#include <cmath>

#include "../core/constants.h"
#include "lfo.h"

namespace engine {
namespace {
constexpr int kWindow = 60 * kSampleRate / 1000;
}

GranularPitch::GranularPitch() { ratio_.reset(1.0f); }

int GranularPitch::windowFrames() const { return kWindow; }

void GranularPitch::prepare() {
    lineL_.prepare(kWindow + 8);
    lineR_.prepare(kWindow + 8);
}

void GranularPitch::reset() {
    lineL_.reset();
    lineR_.reset();
    ratio_.reset(ratio_.target());
    phase_ = 0.0;
}

void GranularPitch::setRatio(float ratio) {
    if (ratio != ratio_.target()) ratio_.setTarget(ratio);
}

void GranularPitch::process(const float* inL, const float* inR, float* outL, float* outR, int frames) {
    for (int i = 0; i < frames; ++i) {
        const float ratio = ratio_.next();
        lineL_.write(inL[i]);
        lineR_.write(inR[i]);
        float l = 0.0f, r = 0.0f;
        for (int tap = 0; tap < 2; ++tap) {
            float p = static_cast<float>(phase_) + 0.5f * static_cast<float>(tap);
            if (p >= 1.0f) p -= 1.0f;
            const float s = fastSin(0.5f * p);  // sin(pi * p); kuadrat dua butirnya selalu berjumlah 1
            const float delay = 1.0f + p * static_cast<float>(kWindow);
            l += lineL_.readCubic(delay) * s * s;
            r += lineR_.readCubic(delay) * s * s;
        }
        outL[i] = l;
        outR[i] = r;
        phase_ += (1.0 - ratio) / kWindow;
        phase_ -= std::floor(phase_);
    }
}

}  // namespace engine
