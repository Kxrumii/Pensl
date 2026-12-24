#include "granular_pitch.h"

#include <algorithm>
#include <cmath>

#include "lfo.h"

namespace engine {

GranularPitch::GranularPitch(int windowFrames) : window_(windowFrames) { ratio_.reset(1.0f); }

int GranularPitch::windowFrames() const { return window_; }

void GranularPitch::prepare() {
    lineL_.prepare(window_ + 8);
    lineR_.prepare(window_ + 8);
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
            const float delay = 1.0f + p * static_cast<float>(window_);
            l += lineL_.readCubic(delay) * s * s;
            r += lineR_.readCubic(delay) * s * s;
        }
        outL[i] = l;
        outR[i] = r;
        advancePhase(ratio);
    }
}

void GranularPitch::processMono(const float* in, float* out, int frames) {
    for (int i = 0; i < frames; ++i) {
        const float ratio = ratio_.next();
        lineL_.write(in[i]);
        float sOut = 0.0f;
        for (int tap = 0; tap < 2; ++tap) {
            float p = static_cast<float>(phase_) + 0.5f * static_cast<float>(tap);
            if (p >= 1.0f) p -= 1.0f;
            const float s = fastSin(0.5f * p);  // sin(pi * p); kuadrat dua butirnya selalu berjumlah 1
            const float delay = 1.0f + p * static_cast<float>(window_);
            sOut += lineL_.readCubic(delay) * s * s;
        }
        out[i] = sOut;
        advancePhase(ratio);
    }
}

void GranularPitch::advance(const float* inL, const float* inR, int frames) {
    for (int i = 0; i < frames; ++i) {
        lineL_.write(inL[i]);
        lineR_.write(inR[i]);
        advancePhase(ratio_.next());
    }
}

void GranularPitch::advancePhase(float ratio) {
    if (ratio != 1.0f) {
        phase_ += (1.0 - ratio) / window_;
    } else {
        // Kedua butir pada tunda yang berbeda menjadi filter sisir. Fase digeser ke kelipatan 0,5
        // terdekat, di mana hanya satu butir yang berbunyi, sama seperti keadaan sesudah reset.
        const double target = 0.5 * std::round(2.0 * phase_);
        // Paling jauh meleset 2% nada selama di bawah 1 detik.
        const double settle = 0.02 / window_;
        phase_ += std::min(std::max(target - phase_, -settle), settle);
    }
    phase_ -= std::floor(phase_);
}

}  // namespace engine
