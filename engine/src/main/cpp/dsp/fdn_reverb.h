// Reverb jaringan tunda umpan balik (FDN) 8 jalur dengan matriks Hadamard. Keluaran hanya wet, tanpa pre-delay.
#pragma once

#include <array>
#include <cmath>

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
    // Penguat supaya wet sekeras sumbernya di semua size dan decay. Dipanggil sekali per sampel; pasang
    // sesudah titik ambil umpan balik. Sesudah decay atau size diubah, nilainya bergeser secepat energi ekor
    // yang sedang beredar, supaya ekor lama tidak tiba-tiba diperkeras.
    float makeup() {
        if (energy_ != energyTarget_) {
            energy_ += follow_ * (energyTarget_ - energy_);
            if (std::fabs(energyTarget_ - energy_) <= 1e-6 * energyTarget_) energy_ = energyTarget_;
            updateLevels();
        }
        return makeup_;
    }
    // Penguatan jalur balik dari luar pada amount 0..1. Sebanding dengan 1 - g karena penguatan di puncak
    // resonansi sebanding dengan 1 / (1 - g); dengan begitu loop tetap meluruh pada decay berapa pun.
    float feedGain(float amount) const { return amount * kFeedGain * loss_; }

private:
    static constexpr int kLines = 8;
    static constexpr int kDiffusers = 4;
    static constexpr int kModPeriod = 32;
    static constexpr float kFeedGain = 3.0f;

    void updateModulation();
    void updateLevels();

    std::array<FracDelay, kLines> lines_;
    std::array<std::array<FracDelay, kDiffusers>, 2> diffusers_;
    std::array<SmoothedValue, kLines> length_, gain_;
    SmoothedValue damp_;
    double energy_ = 1.0, energyTarget_ = 1.0, follow_ = 1.0;  // energi ekor relatif, 1 / (1 - g^2)
    float makeup_ = 0.0f, loss_ = 0.0f;
    std::array<float, kLines> lowpass_{};
    std::array<double, kLines> phase_{};
    std::array<float, kLines> mod_{}, modSlope_{};
    int modStep_ = 0;
};

}  // namespace engine
