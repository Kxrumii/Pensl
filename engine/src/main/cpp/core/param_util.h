// Pembersih nilai parameter dari UI atau preset: NaN diganti default, tak hingga dan di luar rentang dijepit.
#pragma once

#include <algorithm>
#include <cmath>

namespace engine {

inline float sanitizeParam(float v, float min, float max, float def) {
    if (std::isnan(v)) v = def;
    return std::min(std::max(v, min), max);
}

}  // namespace engine
