// Chorus tiga suara untuk node Pendar. Telat, laju, dan fase tiap suara berasal dari pengukuran (Riset 09).
#pragma once

#include <algorithm>
#include <array>
#include <cmath>

#include "../core/constants.h"
#include "biquad.h"
#include "frac_delay.h"
#include "lfo.h"

namespace engine {

class PendarChorus {
public:
    // Mengalokasikan memori (bukan thread audio).
    void prepare() {
        for (auto& line : lines_) line.prepare(kMaxFrames);
        const double fs = static_cast<double>(kSampleRate);
        for (int c = 0; c < 2; ++c) {
            // High-pass Butterworth orde empat (dua biquad) dan low-pass orde dua.
            filters_[c][0].set(makeHighPass(fs, kLowCutHz, 0.5411961));
            filters_[c][1].set(makeHighPass(fs, kLowCutHz, 1.3065630));
            filters_[c][2].set(makeLowPass(fs, kHighCutHz, 0.7071068));
        }
        reset();
    }

    void reset() {
        for (auto& line : lines_) line.reset();
        for (auto& channel : filters_)
            for (auto& f : channel) f.reset();
        for (auto& p : phase_) p = 0.0;
    }

    // Ayunan telat dalam ms untuk drift 0..1.
    static float depthMs(float drift) {
        return drift <= 0.45f ? 3.85f * drift : 1.7325f + 6.85f * (drift - 0.45f);
    }

    // width 0 membuat kanan sama dengan kiri; 0,7 memakai beda fase hasil pengukuran.
    void tick(float inL, float inR, float drift, float width, float& outL, float& outR) {
        lines_[0].write(inL);
        lines_[1].write(inR);
        const float depth = depthMs(drift) * kFramesPerMs;
        // Suara ketiga menguat bersama drift; daya total dijaga tetap.
        const float third = std::min(0.5f, 0.15f + 0.75f * drift);
        const float gain = std::sqrt(kPower / (2.0f + third * third));
        float l = 0.0f, r = 0.0f;
        for (size_t v = 0; v < kVoices.size(); ++v) {
            const Voice& voice = kVoices[v];
            const float level = v == 2 ? gain * third : gain;
            const float phase = static_cast<float>(phase_[v]) + voice.phase;
            float right = phase + voice.rightOffset * width / 0.7f;
            const float left = phase - std::floor(phase);
            right -= std::floor(right);
            const float center = voice.centerMs * kFramesPerMs;
            l += level * lines_[0].readCubic(center + depth * fastSin(left));
            r += level * lines_[1].readCubic(center + depth * fastSin(right));
            phase_[v] += static_cast<double>(voice.rateHz) / kSampleRate;
            if (phase_[v] >= 1.0) phase_[v] -= 1.0;
        }
        outL = filter(0, l);
        outR = filter(1, r);
    }

private:
    struct Voice {
        float centerMs, rateHz, phase, rightOffset;
    };
    static constexpr std::array<Voice, 3> kVoices = {{
        {13.0f, 0.45f, 77.0f / 360.0f, 76.0f / 360.0f},
        {15.8f, 0.40f, 342.0f / 360.0f, 115.0f / 360.0f},
        {17.4f, 0.385f, 8.0f / 360.0f, 188.0f / 360.0f},
    }};
    static constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;
    static constexpr int kMaxFrames = 30 * kSampleRate / 1000;
    static constexpr float kPower = 1.1f;  // jumlah daya tiga suara; disetel supaya level keluarannya sama dengan Purpl
    static constexpr double kLowCutHz = 120.0;
    static constexpr double kHighCutHz = 7500.0;

    float filter(int c, float x) {
        double y = x;
        for (auto& f : filters_[c]) y = f.process(y);
        return std::fabs(y) < 1e-20 ? 0.0f : static_cast<float>(y);
    }

    std::array<FracDelay, 2> lines_;
    std::array<std::array<Biquad, 3>, 2> filters_;
    std::array<double, 3> phase_{};
};

}  // namespace engine
