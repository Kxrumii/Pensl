// Pembantu tes perilaku node efek: membuat node dengan parameter, memproses, dan mengukur.
#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <memory>
#include <vector>

#include "../core/constants.h"
#include "../graph/node.h"
#include "../graph/node_registry.h"
#include "../graph/node_types.h"

namespace nodetest {

constexpr double kPi = 3.14159265358979323846;

struct Buf {
    std::vector<float> l, r;
    explicit Buf(size_t n = 0) : l(n, 0.0f), r(n, 0.0f) {}
    size_t size() const { return l.size(); }
};

inline Buf sine(size_t n, double hz, float amp) {
    Buf b(n);
    for (size_t i = 0; i < n; ++i)
        b.l[i] = b.r[i] = amp * static_cast<float>(std::sin(2.0 * kPi * hz * static_cast<double>(i) / 48000.0));
    return b;
}

inline Buf noise(size_t n, float amp, uint32_t seed = 11) {
    Buf b(n);
    uint32_t x = seed;
    auto next = [&]() {
        x = x * 1664525u + 1013904223u;
        return (static_cast<float>(x >> 8) / 8388608.0f - 1.0f) * amp;
    };
    for (size_t i = 0; i < n; ++i) {
        b.l[i] = next();
        b.r[i] = next();
    }
    return b;
}

inline std::unique_ptr<engine::Node> make(int type, const std::vector<float>& params) {
    auto n = engine::createNode(type);
    n->prepare();
    for (size_t i = 0; i < params.size(); ++i) n->setParam(static_cast<int>(i), params[i]);
    n->reset();
    return n;
}

inline Buf run(engine::Node& node, const Buf& in, int block = engine::kMaxBlock) {
    Buf out(in.size());
    for (size_t pos = 0; pos < in.size(); pos += static_cast<size_t>(block)) {
        const int n = static_cast<int>(std::min<size_t>(static_cast<size_t>(block), in.size() - pos));
        const engine::StereoIn si{in.l.data() + pos, in.r.data() + pos};
        node.process(&si, 1, engine::StereoOut{out.l.data() + pos, out.r.data() + pos}, n);
    }
    return out;
}

inline Buf run(int type, const std::vector<float>& params, const Buf& in) {
    auto n = make(type, params);
    return run(*n, in);
}

// Amplitudo komponen sinus pada frekuensi hz (korelasi dengan jendela Hann) di rentang [from, to).
inline double amplitudeAt(const std::vector<float>& x, double hz, size_t from, size_t to) {
    double re = 0, im = 0, sum = 0;
    const double n = static_cast<double>(to - from);
    for (size_t i = from; i < to; ++i) {
        const double w = 0.5 - 0.5 * std::cos(2.0 * kPi * static_cast<double>(i - from) / n);
        const double ph = 2.0 * kPi * hz * static_cast<double>(i) / 48000.0;
        re += w * x[i] * std::cos(ph);
        im += w * x[i] * std::sin(ph);
        sum += w;
    }
    return 2.0 * std::sqrt(re * re + im * im) / sum;
}

inline double rms(const std::vector<float>& x, size_t from, size_t to) {
    double e = 0;
    for (size_t i = from; i < to; ++i) e += static_cast<double>(x[i]) * x[i];
    return std::sqrt(e / static_cast<double>(to - from));
}

inline float peak(const std::vector<float>& x, size_t from, size_t to) {
    float p = 0;
    for (size_t i = from; i < to; ++i) p = std::max(p, std::fabs(x[i]));
    return p;
}

inline double db(double ratio) { return 20.0 * std::log10(std::max(ratio, 1e-12)); }

// Porsi energi pita [lo, hi) Hz terhadap seluruh spektrum di rentang [from, to), dalam dB. FFT radix-2.
inline double bandShareDb(const std::vector<float>& x, size_t from, size_t to, double lo, double hi) {
    size_t n = 1;
    while (n < to - from) n <<= 1;
    std::vector<double> re(n, 0.0), im(n, 0.0);
    for (size_t i = from; i < to; ++i) re[i - from] = x[i];
    for (size_t i = 1, j = 0; i < n; ++i) {
        size_t bit = n >> 1;
        for (; j & bit; bit >>= 1) j ^= bit;
        j |= bit;
        if (i < j) std::swap(re[i], re[j]);
    }
    for (size_t len = 2; len <= n; len <<= 1) {
        for (size_t i = 0; i < n; i += len) {
            for (size_t k = 0; k < len / 2; ++k) {
                const double a = -2.0 * kPi * static_cast<double>(k) / static_cast<double>(len);
                const double wr = std::cos(a), wi = std::sin(a);
                const size_t p = i + k, q = p + len / 2;
                const double vr = re[q] * wr - im[q] * wi, vi = re[q] * wi + im[q] * wr;
                re[q] = re[p] - vr;
                im[q] = im[p] - vi;
                re[p] += vr;
                im[p] += vi;
            }
        }
    }
    double band = 0.0, total = 1e-30;
    for (size_t k = 1; k < n / 2; ++k) {
        const double e = re[k] * re[k] + im[k] * im[k];
        const double hz = static_cast<double>(k) * 48000.0 / static_cast<double>(n);
        total += e;
        if (hz >= lo && hz < hi) band += e;
    }
    return 10.0 * std::log10(band / total + 1e-12);
}

}  // namespace nodetest
