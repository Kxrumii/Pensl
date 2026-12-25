#include <algorithm>
#include <cmath>
#include <vector>

#include "../dsp/resampler.h"
#include "test_harness.h"

using engine::Resampler;

namespace {

constexpr double kTau = 6.283185307179586;

std::vector<float> sine(double hz, int rate, int frames, int channels = 1) {
    std::vector<float> x(static_cast<size_t>(frames) * static_cast<size_t>(channels));
    for (int i = 0; i < frames; ++i)
        for (int c = 0; c < channels; ++c)
            x[static_cast<size_t>(i * channels + c)] =
                static_cast<float>(0.5 * std::sin(kTau * hz * (c + 1) * i / rate));
    return x;
}

std::vector<float> run(int inRate, int outRate, int channels, const std::vector<float>& in, int block) {
    Resampler r(inRate, outRate, channels);
    std::vector<float> out;
    const int frames = static_cast<int>(in.size()) / channels;
    for (int done = 0; done < frames; done += block)
        r.process(in.data() + done * channels, std::min(block, frames - done), out);
    r.finish(out);
    return out;
}

// Energi selisih terhadap sinus ideal, dibanding energi sinusnya, tanpa 10 ms di tepi.
double residualDb(const std::vector<float>& x, double hz, int rate, int channels, int channel) {
    const int frames = static_cast<int>(x.size()) / channels, edge = rate / 100;
    double err = 0, ref = 0;
    for (int i = edge; i < frames - edge; ++i) {
        const double ideal = 0.5 * std::sin(kTau * hz * i / rate);
        const double d = x[static_cast<size_t>(i * channels + channel)] - ideal;
        err += d * d;
        ref += ideal * ideal;
    }
    return 10.0 * std::log10(err / ref + 1e-30);
}

double rms(const std::vector<float>& x, int edge) {
    double e = 0;
    for (size_t i = static_cast<size_t>(edge); i + static_cast<size_t>(edge) < x.size(); ++i)
        e += static_cast<double>(x[i]) * x[i];
    return std::sqrt(e / static_cast<double>(x.size() - 2 * static_cast<size_t>(edge)));
}

}  // namespace

TEST(resampler_keeps_a_sine_clean) {
    const auto out = run(44100, 48000, 1, sine(1000, 44100, 44100), 4096);
    CHECK(residualDb(out, 1000, 48000, 1, 0) < -80.0);
}

TEST(resampler_passband_stays_flat_near_the_top) {
    const auto out = run(44100, 48000, 1, sine(18000, 44100, 44100), 4096);
    CHECK(std::fabs(20.0 * std::log10(rms(out, 480) / (0.5 / std::sqrt(2.0)))) < 0.1);
}

TEST(resampler_keeps_channels_apart) {
    const auto out = run(44100, 48000, 2, sine(1000, 44100, 44100, 2), 512);
    CHECK(residualDb(out, 1000, 48000, 2, 0) < -80.0);
    CHECK(residualDb(out, 2000, 48000, 2, 1) < -80.0);
}

TEST(resampler_output_length_matches_ratio) {
    for (const int frames : {1, 100, 44100, 44117}) {
        const auto out = run(44100, 48000, 1, sine(500, 44100, frames), 1024);
        CHECK(std::fabs(static_cast<double>(out.size()) - frames * 48000.0 / 44100.0) <= 1.0);
    }
}

TEST(resampler_is_block_size_independent) {
    const auto in = sine(997, 44100, 20000, 2);
    const auto whole = run(44100, 48000, 2, in, 20000);
    CHECK(run(44100, 48000, 2, in, 1) == whole);
    CHECK(run(44100, 48000, 2, in, 7) == whole);
    CHECK(run(44100, 48000, 2, in, 4096) == whole);
}

TEST(resampler_rejects_images_when_downsampling) {
    const auto out = run(96000, 48000, 1, sine(30000, 96000, 96000), 4096);
    CHECK(20.0 * std::log10(rms(out, 480) / (0.5 / std::sqrt(2.0)) + 1e-30) < -70.0);
}

TEST(resampler_same_rate_is_passthrough) {
    const auto in = sine(1234, 48000, 5000, 2);
    CHECK(run(48000, 48000, 2, in, 333) == in);
}

TEST(resampler_handles_low_and_very_high_rates) {
    for (const int rate : {8000, 11025, 22050, 192000, 384000}) {
        const auto out = run(rate, 48000, 1, sine(400, rate, rate), 2048);
        CHECK(residualDb(out, 400, 48000, 1, 0) < -70.0);
        CHECK(std::fabs(static_cast<double>(out.size()) - 48000.0) <= 1.0);
    }
}
