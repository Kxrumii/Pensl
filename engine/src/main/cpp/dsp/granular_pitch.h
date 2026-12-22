// Pitch shifter granular: dua butir berselang pada delay line dengan jendela Hann. Tanpa latensi tambahan.
#pragma once

#include "../core/smoothed_value.h"
#include "frac_delay.h"

namespace engine {

class GranularPitch {
public:
    GranularPitch();

    void prepare();
    void reset();
    void setRatio(float ratio);
    void process(const float* inL, const float* inR, float* outL, float* outR, int frames);
    int latencyFrames() const { return 0; }
    int windowFrames() const;

private:
    FracDelay lineL_, lineR_;
    SmoothedValue ratio_;
    double phase_ = 0.0;
};

}  // namespace engine
