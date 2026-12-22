// Osilator frekuensi rendah dengan sinus aproksimasi (tanpa std::sin per sampel).
#pragma once

#include <cmath>

#include "../core/constants.h"

namespace engine {

// sin(2*pi*phase) untuk phase 0..1, galat di bawah 0,2% (parabola dengan koreksi).
inline float fastSin(float phase) {
    float x = 2.0f * phase - 1.0f;  // -1..1, sin(2*pi*phase) = -sin(pi*x)
    const float y = 4.0f * x * (1.0f - std::fabs(x));
    return -(0.225f * (y * std::fabs(y) - y) + y);
}

class Lfo {
public:
    void setRate(float hz) { inc_ = static_cast<double>(hz) / kSampleRate; }
    void reset(float phase) { phase_ = phase - std::floor(phase); }

    float next() {
        const float v = fastSin(static_cast<float>(phase_));
        phase_ += inc_;
        if (phase_ >= 1.0) phase_ -= 1.0;
        return v;
    }

private:
    double phase_ = 0.0;
    double inc_ = 0.0;
};

}  // namespace engine
