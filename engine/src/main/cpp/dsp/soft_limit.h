// Pembatas lunak untuk sinyal wet: lurus sampai ±1, lalu melengkung dan tidak pernah melewati ±1,98.
#pragma once

#include <cmath>

#include "shaper.h"

namespace engine {

inline float softLimit(float x) {
    const float a = std::fabs(x);
    return a <= 1.0f ? x : std::copysign(1.0f + 0.98f * fastTanh(a - 1.0f), x);
}

}  // namespace engine
