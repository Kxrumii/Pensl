// Tes master offline: true peak, limiter lookahead, downmix, dan berkas sebagian.
#include <unistd.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <string>
#include <vector>

#include "../analysis/analyzer.h"
#include "../offline/master.h"
#include "../offline/wav_float_sink.h"
#include "test_harness.h"

using namespace engine;

namespace {

constexpr double kTau = 6.283185307179586;

std::string tmp(const char* name) {
    return (std::filesystem::temp_directory_path() /
            (std::string("engine_master_") + std::to_string(::getpid()) + "_" + name + ".wav"))
        .string();
}

bool writeStereo(const std::string& path, const std::vector<float>& l, const std::vector<float>& r) {
    WavFloatSink sink(path);
    return sink.write(l.data(), r.data(), static_cast<int>(l.size())) && sink.finish();
}

struct Wav {
    int channels = 0;
    std::vector<float> samples;  // berselang-seling
};

Wav readWav(const std::string& path) {
    Wav w;
    std::ifstream in(path, std::ios::binary);
    unsigned char h[44];
    if (!in.read(reinterpret_cast<char*>(h), 44)) return w;
    uint16_t channels = 0;
    uint32_t bytes = 0;
    std::memcpy(&channels, h + 22, 2);
    std::memcpy(&bytes, h + 40, 4);
    w.channels = channels;
    w.samples.resize(bytes / 4);
    in.read(reinterpret_cast<char*>(w.samples.data()), static_cast<std::streamsize>(bytes));
    return w;
}

bool runMaster(const std::string& in, const std::string& out, const MasterOptions& options) {
    std::string error;
    MasterJob job(in, out, options);
    if (!job.open(&error)) return false;
    for (;;) {
        const MasterJob::Step s = job.step(&error);
        if (s == MasterJob::Step::Done) return true;
        if (s == MasterJob::Step::Failed) return false;
    }
}

double truePeakOf(const std::string& path) {
    AnalysisResult r{};
    std::string error;
    return analyzeFile(path.c_str(), 0, -1, true, &r, &error, true) ? r.truePeakDb : 999.0;
}

std::vector<float> noise(size_t n, float amplitude, uint32_t seed) {
    std::vector<float> x(n);
    for (size_t i = 0; i < n; ++i) {
        seed = seed * 1664525u + 1013904223u;
        x[i] = amplitude * (static_cast<float>(seed >> 8) / static_cast<float>(1u << 23) - 1.0f);
    }
    return x;
}

}  // namespace

TEST(true_peak_reads_intersample_peak) {
    // fs/4 berfase 45 derajat: semua sampel +-0,707 padahal puncak sinusnya 1,0.
    std::vector<float> x(48000);
    for (size_t i = 0; i < x.size(); ++i)
        x[i] = static_cast<float>(std::sin(kTau * 0.25 * static_cast<double>(i) + kTau / 8));
    const std::string path = tmp("isp");
    CHECK(writeStereo(path, x, x));
    AnalysisResult r{};
    std::string error;
    CHECK(analyzeFile(path.c_str(), 0, -1, true, &r, &error, true));
    CHECK_NEAR(r.peakDb, -3.01, 0.05);
    CHECK_NEAR(r.truePeakDb, 0.0, 0.2);
    std::remove(path.c_str());
}

TEST(limiter_holds_ceiling) {
    const std::string in = tmp("loud_in"), out = tmp("loud_out");
    CHECK(writeStereo(in, noise(48000, 2.0f, 1), noise(48000, 2.0f, 2)));
    MasterOptions options;
    options.limit = true;
    options.ceilingDb = -1.0;
    CHECK(runMaster(in, out, options));
    CHECK(truePeakOf(out) <= -0.9);
    CHECK(truePeakOf(out) > -3.0);  // tidak diredam berlebihan
    CHECK_EQ(readWav(out).samples.size(), static_cast<size_t>(96000));
    std::remove(in.c_str());
    std::remove(out.c_str());
}

TEST(limiter_leaves_quiet_signal_alone) {
    const std::vector<float> l = noise(20000, 0.1f, 3), r = noise(20000, 0.1f, 4);
    const std::string in = tmp("quiet_in"), out = tmp("quiet_out");
    CHECK(writeStereo(in, l, r));
    MasterOptions options;
    options.limit = true;
    CHECK(runMaster(in, out, options));
    const Wav w = readWav(out);
    CHECK_EQ(w.samples.size(), l.size() * 2);
    double worst = 0.0;
    for (size_t i = 0; i < l.size() && 2 * i + 1 < w.samples.size(); ++i) {
        worst = std::max(worst, std::fabs(static_cast<double>(w.samples[2 * i]) - l[i]));
        worst = std::max(worst, std::fabs(static_cast<double>(w.samples[2 * i + 1]) - r[i]));
    }
    CHECK(worst < 1e-6);
    std::remove(in.c_str());
    std::remove(out.c_str());
}

TEST(master_applies_gain) {
    const std::vector<float> x(5000, 0.25f);
    const std::string in = tmp("gain_in"), out = tmp("gain_out");
    CHECK(writeStereo(in, x, x));
    MasterOptions options;
    options.gainDb = 6.0205999;
    CHECK(runMaster(in, out, options));
    const Wav w = readWav(out);
    CHECK_EQ(w.channels, 2);
    CHECK_EQ(w.samples.size(), static_cast<size_t>(10000));
    CHECK(!w.samples.empty() && std::fabs(w.samples[1234] - 0.5f) < 1e-6f);
    std::remove(in.c_str());
    std::remove(out.c_str());
}

TEST(mono_is_average) {
    const std::vector<float> l(4000, 0.5f), r(4000, -0.5f);
    const std::string in = tmp("mono_in"), out = tmp("mono_out");
    CHECK(writeStereo(in, l, r));
    MasterOptions options;
    options.mono = true;
    CHECK(runMaster(in, out, options));
    const Wav w = readWav(out);
    CHECK_EQ(w.channels, 1);
    CHECK_EQ(w.samples.size(), static_cast<size_t>(4000));
    double worst = 0.0;
    for (float s : w.samples) worst = std::max(worst, static_cast<double>(std::fabs(s)));
    CHECK(worst < 1e-9);
    // Hasil mono bisa dianalisis lagi.
    AnalysisResult a{};
    std::string error;
    CHECK(analyzeFile(out.c_str(), 0, -1, false, &a, &error));
    CHECK_EQ(a.frames, static_cast<int64_t>(4000));
    std::remove(in.c_str());
    std::remove(out.c_str());
}

TEST(master_leaves_no_file_when_unfinished) {
    const std::vector<float> x(100000, 0.1f);
    const std::string in = tmp("abort_in"), out = tmp("abort_out");
    CHECK(writeStereo(in, x, x));
    {
        std::string error;
        MasterJob job(in, out, MasterOptions{});
        CHECK(job.open(&error));
        CHECK(job.step(&error) == MasterJob::Step::More);
    }
    CHECK(!std::filesystem::exists(out));
    CHECK(!std::filesystem::exists(out + ".part"));
    std::string error;
    MasterJob missing("/nonexistent/x.wav", out, MasterOptions{});
    CHECK(!missing.open(&error));
    CHECK(!error.empty());
    std::remove(in.c_str());
}
