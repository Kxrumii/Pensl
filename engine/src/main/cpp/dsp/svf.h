// State variable filter topologi TPT: tetap stabil saat cutoff dimodulasi cepat.
#pragma once

#include <algorithm>
#include <cmath>

#include "../core/constants.h"

namespace engine {

class Svf {
public:
    void set(float hz, float q) {
        const double f = std::min(std::max(static_cast<double>(hz), 10.0), 0.45 * kSampleRate);
        const double g = std::tan(3.14159265358979323846 * f / kSampleRate);
        k_ = 1.0 / std::min(std::max(static_cast<double>(q), 0.1), 20.0);
        a1_ = 1.0 / (1.0 + g * (g + k_));
        a2_ = g * a1_;
        a3_ = g * a2_;
    }

    void reset() { ic1_ = ic2_ = 0.0; }

    void tick(float x, float& lp, float& bp, float& hp) {
        const double v3 = x - ic2_;
        const double v1 = a1_ * ic1_ + a2_ * v3;
        const double v2 = ic2_ + a2_ * ic1_ + a3_ * v3;
        ic1_ = flush(2.0 * v1 - ic1_);
        ic2_ = flush(2.0 * v2 - ic2_);
        lp = static_cast<float>(v2);
        bp = static_cast<float>(v1);
        hp = static_cast<float>(x - k_ * v1 - v2);
    }

private:
    // Ekor yang meluruh tidak boleh menjadi denormal di thread tanpa flush-to-zero.
    static double flush(double v) { return std::fabs(v) < 1e-20 ? 0.0 : v; }

    double k_ = 1.4, a1_ = 1.0, a2_ = 0.0, a3_ = 0.0;
    double ic1_ = 0.0, ic2_ = 0.0;
};

}  // namespace engine
