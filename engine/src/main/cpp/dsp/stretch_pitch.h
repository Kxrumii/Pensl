// Pitch shifter Signalsmith Stretch di balik FIFO blok tetap, supaya hasilnya tidak bergantung pada
// ukuran blok pemanggil.
#pragma once

#include <array>
#include <memory>

#include "../core/smoothed_value.h"

namespace engine {

class StretchPitch {
public:
    // channels 1: hanya kanal kiri yang diproses, hasilnya disalin ke kanan.
    explicit StretchPitch(int channels = 2);
    ~StretchPitch();

    // Mengalokasikan memori (bukan thread audio).
    void prepare();
    void reset();
    void setRatio(float ratio);
    void process(const float* inL, const float* inR, float* outL, float* outR, int frames);
    // Berlaku setelah prepare().
    int latencyFrames() const;

private:
    static constexpr int kChunk = 64;
    struct Impl;

    std::unique_ptr<Impl> impl_;
    std::array<std::array<float, kChunk>, 2> in_{}, out_{};
    SmoothedValue ratio_;
    int channels_;
    int pos_ = 0;
};

}  // namespace engine
