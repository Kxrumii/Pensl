// Saturasi lembut: aproksimasi rasional tanh, tepat +-1 di +-3.
#pragma once

#include <algorithm>

namespace engine {

inline float fastTanh(float x) {
    x = std::min(std::max(x, -3.0f), 3.0f);
    const float x2 = x * x;
    return x * (27.0f + x2) / (27.0f + 9.0f * x2);
}

}  // namespace engine
