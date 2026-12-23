#include "resampler.h"

#include <algorithm>
#include <cmath>
#include <numeric>

namespace engine {

namespace {

constexpr int kPhases = 512;
constexpr double kPi = 3.14159265358979323846;
constexpr double kAttenuationDb = 100.0;

double besselI0(double x) {
    double sum = 1.0, term = 1.0;
    for (int k = 1; k < 64; ++k) {
        const double f = x / (2.0 * k);
        term *= f * f;
        sum += term;
        if (term < 1e-18 * sum) break;
    }
    return sum;
}

}  // namespace

Resampler::Resampler(int inRate, int outRate, int channels) : channels_(channels) {
    const int64_t g = std::gcd(static_cast<int64_t>(inRate), static_cast<int64_t>(outRate));
    up_ = outRate / g;
    down_ = inRate / g;
    if (up_ == down_) return;

    // Pita lolos sampai 90% Nyquist terendah, pita henti mulai di Nyquist itu.
    const double stop = 0.5 * std::min(inRate, outRate);
    const double transition = 0.1 * stop;
    const double fc = (stop - 0.5 * transition) / inRate;  // siklus per sampel masukan
    const double taps = (kAttenuationDb - 8.0) / (2.285 * 2.0 * kPi * transition / inRate);
    half_ = static_cast<int>(std::ceil(taps / 2.0)) + 1;
    const double beta = 0.1102 * (kAttenuationDb - 8.7);
    const double norm = besselI0(beta);

    const int width = 2 * half_;
    table_.assign(static_cast<size_t>(kPhases + 1) * static_cast<size_t>(width), 0.0f);
    std::vector<double> row(static_cast<size_t>(width));
    for (int p = 0; p <= kPhases; ++p) {
        const double frac = static_cast<double>(p) / kPhases;
        double sum = 0.0;
        for (int j = 0; j < width; ++j) {
            const double t = j - half_ + 1 - frac;
            const double x = t / half_;
            double v = 0.0;
            if (std::fabs(x) < 1.0) {
                const double arg = 2.0 * kPi * fc * t;
                const double sinc = std::fabs(arg) < 1e-12 ? 1.0 : std::sin(arg) / arg;
                v = 2.0 * fc * sinc * besselI0(beta * std::sqrt(1.0 - x * x)) / norm;
            }
            row[static_cast<size_t>(j)] = v;
            sum += v;
        }
        // Tiap fase dibuat bergain DC tepat satu, supaya level tidak berdenyut antarfase.
        for (int j = 0; j < width; ++j)
            table_[static_cast<size_t>(p) * static_cast<size_t>(width) + static_cast<size_t>(j)] =
                static_cast<float>(row[static_cast<size_t>(j)] / sum);
    }
    // Sebelum awal berkas dianggap hening.
    base_ = -half_;
    buffer_.assign(static_cast<size_t>(half_) * static_cast<size_t>(channels_), 0.0f);
}

void Resampler::process(const float* in, int frames, std::vector<float>& out) {
    if (frames <= 0) return;
    const size_t n = static_cast<size_t>(frames) * static_cast<size_t>(channels_);
    if (up_ == down_) {
        out.insert(out.end(), in, in + n);
        return;
    }
    buffer_.insert(buffer_.end(), in, in + n);
    total_ += frames;
    produce(out, total_ - half_);
}

void Resampler::finish(std::vector<float>& out) {
    if (up_ == down_) return;
    buffer_.insert(buffer_.end(), static_cast<size_t>(half_) * static_cast<size_t>(channels_), 0.0f);
    produce(out, total_);
}

// Menghasilkan semua keluaran dengan posisi masukan di bawah `limit`.
void Resampler::produce(std::vector<float>& out, int64_t limit) {
    const int width = 2 * half_;
    while (pos_ < limit) {
        const double phase = static_cast<double>(rem_) * kPhases / static_cast<double>(up_);
        const int p = static_cast<int>(phase);
        const float mixNext = static_cast<float>(phase - p);
        const float* a = table_.data() + static_cast<size_t>(p) * static_cast<size_t>(width);
        const float* b = a + width;
        const float* x = buffer_.data() + static_cast<size_t>(pos_ - half_ + 1 - base_) * static_cast<size_t>(channels_);
        for (int c = 0; c < channels_; ++c) {
            double acc = 0.0;
            for (int j = 0; j < width; ++j) acc += static_cast<double>(a[j] + mixNext * (b[j] - a[j])) * x[j * channels_ + c];
            out.push_back(static_cast<float>(acc));
        }
        rem_ += down_;
        pos_ += rem_ / up_;
        rem_ %= up_;
    }
    const int64_t drop = std::min(pos_ - half_ + 1 - base_, static_cast<int64_t>(buffer_.size()) / channels_);
    if (drop > 0) {
        buffer_.erase(buffer_.begin(), buffer_.begin() + static_cast<std::ptrdiff_t>(drop * channels_));
        base_ += drop;
    }
}

}  // namespace engine
