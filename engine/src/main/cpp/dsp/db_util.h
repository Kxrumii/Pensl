// Konversi desibel. Lantai 1e-9 pada toDb menjaga log10(0) tidak menghasilkan -inf (sama dengan :dsp v1).
#pragma once

#include <algorithm>
#include <cmath>

namespace engine {

inline double toDb(double x) { return 20.0 * std::log10(std::max(std::fabs(x), 1e-9)); }
inline double fromDb(double db) { return std::pow(10.0, db / 20.0); }

}  // namespace engine
