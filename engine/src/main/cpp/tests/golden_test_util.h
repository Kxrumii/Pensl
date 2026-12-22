// Pembaca vektor emas untuk tes paritas. Berkas .f32 adalah float32 little-endian tanpa header.
// ENGINE_GOLDEN_DIR didefinisikan CMake (lihat CMakeLists.txt) ke direktori tests/golden.
#pragma once

#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <vector>

#ifndef ENGINE_GOLDEN_DIR
#error "ENGINE_GOLDEN_DIR belum didefinisikan"
#endif

namespace golden {

inline std::string path(const std::string& name) { return std::string(ENGINE_GOLDEN_DIR) + "/" + name; }

// Memuat tes/golden/<name>.f32. Berkas yang hilang menghentikan tes dengan pesan jelas.
inline std::vector<float> loadGolden(const char* name) {
    const std::string p = path(std::string(name) + ".f32");
    std::FILE* f = std::fopen(p.c_str(), "rb");
    if (!f) {
        std::fprintf(stderr, "  vektor emas tidak ada: %s (jalankan GoldenVectorsTest dengan UPDATE_GOLDEN=1)\n", p.c_str());
        std::abort();
    }
    std::vector<float> v;
    float buf[4096];
    size_t n;
    while ((n = std::fread(buf, sizeof(float), 4096, f)) > 0) v.insert(v.end(), buf, buf + n);
    std::fclose(f);
    return v;
}

// Selisih mutlak terbesar. Panjang berbeda dianggap tak hingga.
inline float maxAbsDiff(const std::vector<float>& a, const std::vector<float>& b) {
    if (a.size() != b.size()) return INFINITY;
    float m = 0.0f;
    for (size_t i = 0; i < a.size(); ++i) {
        const float d = std::fabs(a[i] - b[i]);
        if (!(d <= m)) m = d;  // NaN ikut menjadi hasil
    }
    return m;
}

}  // namespace golden
