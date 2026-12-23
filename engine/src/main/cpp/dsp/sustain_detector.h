// Detektor nada yang ditahan: 0 saat hening, derau dasar, atau nada pendek; naik ke 1 bila bunyi bertahan
// lebih dari 300 ms tanpa serangan (onset) baru.
#pragma once

#include <cmath>

namespace engine {

class SustainDetector {
public:
    void reset() {
        fast_ = slow_ = gate_ = 0.0f;
        held_ = 0;
    }

    float tick(float l, float r) {
        const float in = std::fmax(std::fabs(l), std::fabs(r));
        fast_ += (in - fast_) * (in > fast_ ? kFastAttack : kFastRelease);
        slow_ += (fast_ - slow_) * kSlow;
        if (fast_ < 1e-9f) fast_ = 0.0f;
        if (slow_ < 1e-9f) slow_ = 0.0f;
        const bool quiet = fast_ < kFloor;
        const bool onset = fast_ > 2.0f * slow_;  // naik lebih dari 6 dB di atas rata-ratanya
        if (quiet || onset)
            held_ = 0;
        else if (held_ < kHoldFrames)
            ++held_;
        const float target = held_ >= kHoldFrames ? 1.0f : 0.0f;
        gate_ += (target - gate_) * (target > gate_ ? kOpen : kClose);
        if (gate_ < 1e-9f) gate_ = 0.0f;
        return gate_;
    }

private:
    // Koefisien 1 - exp(-1 / (tau * 48000)).
    static constexpr float kFastAttack = 0.0103627f;    // 2 ms
    static constexpr float kFastRelease = 0.000416580f; // 50 ms
    static constexpr float kSlow = 0.000208312f;        // 100 ms
    static constexpr float kOpen = 0.0000520820f;       // 400 ms
    static constexpr float kClose = 0.000104161f;       // 200 ms
    static constexpr float kFloor = 0.0056f;            // -45 dBFS
    static constexpr int kHoldFrames = 14400;           // 300 ms

    float fast_ = 0.0f, slow_ = 0.0f, gate_ = 0.0f;
    int held_ = 0;
};

}  // namespace engine
