// Reverb jaringan tunda umpan balik (FDN) 8 jalur dengan matriks Hadamard. Keluaran hanya wet, tanpa pre-delay.
#pragma once

#include <array>

#include "../core/smoothed_value.h"
#include "frac_delay.h"

namespace engine {

class FdnReverb {
public:
    FdnReverb();

    // Mengalokasikan memori (bukan thread audio).
    void prepare();
    // Membersihkan ekor dan memasang nilai set() terakhir tanpa ramp.
    void reset();
    // size 0..1, decayS = RT60 dalam detik, damping 0..1. Aman dipanggil di thread audio.
    void set(float size, float decayS, float damping);
    void tick(float inL, float inR, float& outL, float& outR);

private:
    static constexpr int kLines = 8;
    static constexpr int kDiffusers = 4;

    std::array<FracDelay, kLines> lines_;
    std::array<std::array<FracDelay, kDiffusers>, 2> diffusers_;
    std::array<SmoothedValue, kLines> length_, gain_;
    SmoothedValue damp_;
    std::array<float, kLines> lowpass_{};
    std::array<double, kLines> phase_{};
};

}  // namespace engine
