// Ducking sinyal wet mengikuti level sinyal kering (attack 10 ms, release 250 ms, ambang -18 dBFS).
#pragma once

#include <algorithm>
#include <cmath>

namespace engine {

class Ducker {
public:
    void reset() { env_ = 0.0f; }

    // Gain untuk sinyal wet; amount 0 = tanpa ducking, 1 = sampai -20 dB.
    float gain(float dryL, float dryR, float amount) {
        const float in = std::max(std::fabs(dryL), std::fabs(dryR));
        env_ += (in - env_) * (in > env_ ? kAttack : kRelease);
        if (env_ < 1e-9f) env_ = 0.0f;
        return 1.0f - 0.9f * amount * std::min(env_ / kThreshold, 1.0f);
    }

private:
    static constexpr float kThreshold = 0.125f;
    static constexpr float kAttack = 0.00208117f;    // 1 - exp(-1 / (0,010 * 48000))
    static constexpr float kRelease = 0.0000833299f; // 1 - exp(-1 / (0,250 * 48000))
    float env_ = 0.0f;
};

}  // namespace engine
