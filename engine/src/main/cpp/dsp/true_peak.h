// Detektor true peak satu kanal: oversampling 4x dengan FIR polyphase (sinc berjendela Hann, 49 tap). Fase 0 sama
// persis dengan sampel asli, jadi hasilnya tidak pernah di bawah puncak sampel.
#pragma once

#include <array>
#include <cmath>

namespace engine {

class TruePeakDetector {
public:
    // push(x[n]) melaporkan puncak |sinyal| pada rentang waktu [n - kDelay, n - kDelay + 1).
    static constexpr int kDelay = 6;

    TruePeakDetector() {
        constexpr double kPi = 3.14159265358979323846;
        constexpr int kCenter = kDelay * kPhases;
        for (int p = 0; p < kPhases; ++p) {
            double sum = 0.0;
            std::array<double, kTaps> h{};
            for (int j = 0; j < kTaps; ++j) {
                const int k = j * kPhases + p;
                if (k > 2 * kCenter) continue;
                const double t = static_cast<double>(k - kCenter) / kPhases;
                const double sinc = k == kCenter ? 1.0 : std::sin(kPi * t) / (kPi * t);
                const double window = 0.5 + 0.5 * std::cos(kPi * static_cast<double>(k - kCenter) / (kCenter + 1));
                h[static_cast<size_t>(j)] = sinc * window;
                sum += sinc * window;
            }
            for (int j = 0; j < kTaps; ++j)
                taps_[static_cast<size_t>(p)][static_cast<size_t>(j)] = static_cast<float>(h[static_cast<size_t>(j)] / sum);
        }
        // Fase 0: tepat sampel asli (sisa pembulatan dibuang).
        taps_[0].fill(0.0f);
        taps_[0][kDelay] = 1.0f;
    }

    float push(float x) {
        // Riwayat ganda supaya pembacaan tidak perlu modulo.
        pos_ = pos_ == 0 ? kTaps - 1 : pos_ - 1;
        history_[static_cast<size_t>(pos_)] = x;
        history_[static_cast<size_t>(pos_ + kTaps)] = x;
        float peak = 0.0f;
        for (int p = 0; p < kPhases; ++p) {
            float y = 0.0f;
            for (int j = 0; j < kTaps; ++j)
                y += taps_[static_cast<size_t>(p)][static_cast<size_t>(j)] * history_[static_cast<size_t>(pos_ + j)];
            peak = std::fmax(peak, std::fabs(y));
        }
        return peak;
    }

private:
    static constexpr int kPhases = 4;
    static constexpr int kTaps = 2 * kDelay + 1;
    std::array<std::array<float, kTaps>, kPhases> taps_{};
    std::array<float, 2 * kTaps> history_{};
    int pos_ = 0;
};

}  // namespace engine
