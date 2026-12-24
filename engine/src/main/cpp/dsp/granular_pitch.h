// Pitch shifter granular: dua butir berselang pada delay line dengan jendela Hann. Tanpa latensi tambahan.
#pragma once

#include "../core/smoothed_value.h"
#include "frac_delay.h"

namespace engine {

class GranularPitch {
public:
    // windowFrames = panjang butir; makin panjang, goyangan penggesernya makin lambat.
    explicit GranularPitch(int windowFrames = 2880);  // 60 ms

    void prepare();
    void reset();
    void setRatio(float ratio);
    void process(const float* inL, const float* inR, float* outL, float* outR, int frames);
    void processMono(const float* in, float* out, int frames);
    // Tetap isi delay dan ikuti modulasi saat keluaran wet tidak dibutuhkan.
    void advance(const float* inL, const float* inR, int frames);
    int latencyFrames() const { return 0; }
    int windowFrames() const;

private:
    void advancePhase(float ratio);
    FracDelay lineL_, lineR_;
    SmoothedValue ratio_;
    double phase_ = 0.0;
    int window_;
};

}  // namespace engine
