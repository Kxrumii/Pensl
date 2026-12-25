// Tes pengukur analisis (LUFS, puncak, noise floor): paritas terhadap :dsp lewat analysis_cases.txt (dibuat
// GoldenVectorsTest), kasus tepi, pembaca FXPC dan WAV float, dan rentang frame.
#include <unistd.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <limits>
#include <map>
#include <sstream>
#include <string>
#include <vector>

#include "../analysis/analyzer.h"
#include "../core/constants.h"
#include "../io/pcm_cache.h"
#include "../offline/wav_float_sink.h"
#include "golden_test_util.h"
#include "test_harness.h"

using namespace engine;

namespace {

constexpr double kInf = std::numeric_limits<double>::infinity();

struct GoldenCase {
    double lufs, peakDb, noiseFloorDb, roomToneDb;
};

double parseDouble(const std::string& s) {
    if (s == "-Infinity") return -kInf;
    if (s == "Infinity") return kInf;
    return std::stod(s);
}

std::map<std::string, GoldenCase> loadCases() {
    std::map<std::string, GoldenCase> m;
    std::ifstream in(golden::path("analysis_cases.txt"));
    if (!in) {
        std::fprintf(stderr, "  analysis_cases.txt tidak ada (jalankan GoldenVectorsTest dengan UPDATE_GOLDEN=1)\n");
        std::abort();
    }
    std::string line;
    while (std::getline(in, line)) {
        if (line.empty() || line[0] == '#') continue;
        std::istringstream ss(line);
        std::string name, a, b, c, d;
        ss >> name >> a >> b >> c >> d;
        m[name] = {parseDouble(a), parseDouble(b), parseDouble(c), parseDouble(d)};
    }
    return m;
}

// Harus sama dengan GoldenVectorsTest.analysisCases().
std::vector<float> caseSignal(const std::string& name) {
    const std::vector<float> s = golden::loadGolden("speech_in");
    if (name == "speech") return s;
    if (name == "speech_x8") {
        std::vector<float> x(s.size() * 8);
        for (size_t i = 0; i < x.size(); ++i) x[i] = s[i % s.size()];
        return x;
    }
    if (name == "speech_quiet") {
        const float g = static_cast<float>(std::pow(10.0, -75.0 / 20.0));
        std::vector<float> x(s.size());
        for (size_t i = 0; i < s.size(); ++i) x[i] = s[i] * g;
        return x;
    }
    size_t n = 0;
    if (name == "short_100") n = 100;
    if (name == "short_19000") n = 19000;
    if (name == "edge_19200") n = 19200;
    return std::vector<float>(s.begin(), s.begin() + static_cast<std::ptrdiff_t>(n));
}

const char* const kCaseNames[] = {"speech", "speech_x8", "speech_quiet", "short_100", "short_19000", "edge_19200"};

std::string tmpPath(const char* name, const char* ext) {
    return (std::filesystem::temp_directory_path() /
            (std::string("engine_ana_") + std::to_string(::getpid()) + "_" + name + ext))
        .string();
}

bool near(double a, double b, double eps) {
    if (std::isinf(a) || std::isinf(b)) return a == b;
    return std::fabs(a - b) <= eps;
}

std::vector<float> noiseSignal(size_t n, float amp, uint32_t seed) {
    std::vector<float> x(n);
    uint32_t s = seed;
    for (size_t i = 0; i < n; ++i) {
        s = s * 1664525u + 1013904223u;
        x[i] = (static_cast<float>(s >> 8) / 8388608.0f - 1.0f) * amp;
    }
    return x;
}

bool writeMonoCache(const std::string& path, const std::vector<float>& x) {
    return writePcmCache(path, x.data(), nullptr, static_cast<int64_t>(x.size()));
}

bool writeStereoCache(const std::string& path, const std::vector<float>& l, const std::vector<float>& r) {
    return writePcmCache(path, l.data(), r.data(), static_cast<int64_t>(l.size()));
}

bool writeWav(const std::string& path, const std::vector<float>& l, const std::vector<float>& r) {
    WavFloatSink sink(path);
    return sink.write(l.data(), r.data(), static_cast<int>(l.size())) && sink.finish();
}

}  // namespace

TEST(lufs_matches_kotlin_mono) {
    const auto cases = loadCases();
    for (const char* name : kCaseNames) {
        const std::vector<float> x = caseSignal(name);
        const double got = measureIntegratedLufs(x.data(), nullptr, x.size(), true);
        const double want = cases.at(name).lufs;
        std::printf("    %s: C++ %.5f, Kotlin %.5f\n", name, got, want);
        CHECK(near(got, want, 0.01));
    }
}

TEST(lufs_dual_mono_stereo_is_plus_3db) {
    const std::vector<float> x = caseSignal("speech_x8");
    const double mono = measureIntegratedLufs(x.data(), nullptr, x.size(), true);
    const double stereo = measureIntegratedLufs(x.data(), x.data(), x.size(), false);
    std::printf("    mono %.4f, stereo L=R %.4f, selisih %.4f\n", mono, stereo, stereo - mono);
    CHECK_NEAR(stereo - mono, 3.0103, 0.02);
}

TEST(lufs_is_independent_of_chunk_size) {
    const std::vector<float> x = caseSignal("speech_x8");
    const double whole = measureIntegratedLufs(x.data(), nullptr, x.size(), true);
    for (size_t chunk : {size_t{1}, size_t{777}, size_t{4800}, size_t{10000}}) {
        LufsMeter m(true);
        for (size_t pos = 0; pos < x.size(); pos += chunk) m.process(x.data() + pos, nullptr, std::min(chunk, x.size() - pos));
        CHECK_NEAR(m.result(), whole, 1e-9);
    }
}

TEST(lufs_edge_cases) {
    // Review Focus 6: tanpa crash, tanpa NaN, dan -inf untuk senyap, terlalu pendek senyap, atau di bawah gerbang.
    CHECK(measureIntegratedLufs(nullptr, nullptr, 0, true) == -kInf);
    CHECK(measureIntegratedLufs(nullptr, nullptr, 0, false) == -kInf);
    for (size_t n : {size_t{1}, size_t{2}, size_t{100}, size_t{19152}, size_t{19200}, size_t{240000}}) {
        const std::vector<float> silent(n, 0.0f);
        CHECK(measureIntegratedLufs(silent.data(), silent.data(), n, true) == -kInf);
        CHECK(measureIntegratedLufs(silent.data(), silent.data(), n, false) == -kInf);
    }
    // Derau 5 detik di bawah -70 LUFS: gerbang absolut membuang semua blok.
    const std::vector<float> quiet = noiseSignal(240000, 1e-5f, 5u);
    CHECK(measureIntegratedLufs(quiet.data(), nullptr, quiet.size(), true) == -kInf);
    // 399 ms keras: jalur pendek tanpa gerbang tetap menghasilkan nilai terbatas.
    const std::vector<float> loud = noiseSignal(19152, 0.5f, 6u);
    const double v = measureIntegratedLufs(loud.data(), nullptr, loud.size(), true);
    CHECK(std::isfinite(v));
    CHECK(v > -20.0 && v < 0.0);
}

TEST(peak_and_noise_floor_match_kotlin) {
    const auto cases = loadCases();
    for (const char* name : kCaseNames) {
        const std::vector<float> x = caseSignal(name);
        const std::string path = tmpPath(name, ".pcm");
        CHECK(writeMonoCache(path, x));
        AnalysisResult r{};
        std::string err;
        CHECK(analyzeFile(path.c_str(), 0, -1, true, &r, &err));
        const GoldenCase& g = cases.at(name);
        std::printf("    %s: lufs %.3f/%.3f puncak %.3f/%.3f floor %.3f/%.3f tone %.3f/%.3f\n", name, r.lufs, g.lufs,
                    r.peakDb, g.peakDb, r.noiseFloorDb, g.noiseFloorDb, r.roomToneDb, g.roomToneDb);
        CHECK(near(r.lufs, g.lufs, 0.01));
        CHECK(near(r.peakDb, g.peakDb, 0.05));
        CHECK(near(r.noiseFloorDb, g.noiseFloorDb, 0.05));
        CHECK(near(r.roomToneDb, g.roomToneDb, 0.05));
        CHECK_EQ(r.frames, static_cast<int64_t>(x.size()));
        std::remove(path.c_str());
    }
}

TEST(true_peak_only_when_asked) {
    // Sinus fs/4 digeser 45 derajat: sampelnya hanya +-0,707 padahal puncak gelombangnya 1,0.
    std::vector<float> x(48000);
    for (size_t i = 0; i < x.size(); ++i)
        x[i] = static_cast<float>(std::sin(1.57079632679489662 * static_cast<double>(i % 4) + 0.785398163397448310));
    const std::string path = tmpPath("true_peak", ".pcm");
    CHECK(writeMonoCache(path, x));
    AnalysisResult plain{}, measured{};
    std::string err;
    CHECK(analyzeFile(path.c_str(), 0, -1, true, &plain, &err));
    CHECK(analyzeFile(path.c_str(), 0, -1, true, &measured, &err, true));
    CHECK_NEAR(plain.peakDb, -3.01, 0.05);
    CHECK(plain.truePeakDb == plain.peakDb);
    CHECK_NEAR(measured.truePeakDb, 0.0, 0.2);
    std::remove(path.c_str());
}

TEST(analyze_file_formats) {
    // FXPC mono, FXPC stereo (L = R), dan WAV float stereo berisi sinyal yang sama menghasilkan hasil yang sama.
    const std::vector<float> x = caseSignal("speech_x8");
    const std::string mono = tmpPath("fmt_mono", ".pcm"), st = tmpPath("fmt_st", ".pcm"), wav = tmpPath("fmt", ".wav");
    CHECK(writeMonoCache(mono, x));
    CHECK(writeStereoCache(st, x, x));
    CHECK(writeWav(wav, x, x));
    AnalysisResult a{}, b{}, c{};
    std::string err;
    CHECK(analyzeFile(mono.c_str(), 0, -1, true, &a, &err));
    CHECK(analyzeFile(st.c_str(), 0, -1, true, &b, &err));
    CHECK(analyzeFile(wav.c_str(), 0, -1, true, &c, &err));
    for (const AnalysisResult* r : {&b, &c}) {
        CHECK_NEAR(r->lufs, a.lufs, 1e-9);
        CHECK_NEAR(r->peakDb, a.peakDb, 1e-9);
        CHECK_NEAR(r->noiseFloorDb, a.noiseFloorDb, 1e-9);
        CHECK_NEAR(r->roomToneDb, a.roomToneDb, 1e-9);
        CHECK_EQ(r->frames, a.frames);
    }
    // Mode stereo pada berkas stereo L = R: +3,0103 LU di atas mode mono.
    AnalysisResult s{};
    CHECK(analyzeFile(wav.c_str(), 0, -1, false, &s, &err));
    CHECK_NEAR(s.lufs - a.lufs, 3.0103, 0.02);
    std::remove(mono.c_str());
    std::remove(st.c_str());
    std::remove(wav.c_str());
}

TEST(analyze_file_rejects_bad_files) {
    const std::vector<float> x = caseSignal("speech");
    AnalysisResult r{};
    std::string err;

    // Berkas tidak ada.
    CHECK(!analyzeFile("/nonexistent/dir/none.pcm", 0, -1, true, &r, &err));
    CHECK(!err.empty());

    // Magic salah.
    const std::string bad = tmpPath("bad", ".bin");
    {
        std::ofstream f(bad, std::ios::binary);
        std::string junk(200, 'x');
        f.write(junk.data(), static_cast<std::streamsize>(junk.size()));
    }
    err.clear();
    CHECK(!analyzeFile(bad.c_str(), 0, -1, true, &r, &err));
    CHECK(!err.empty());
    std::remove(bad.c_str());

    // Berkas kosong dan berkas lebih pendek dari header.
    const std::string empty = tmpPath("empty", ".bin");
    { std::ofstream f(empty, std::ios::binary); }
    err.clear();
    CHECK(!analyzeFile(empty.c_str(), 0, -1, true, &r, &err));
    CHECK(!err.empty());
    std::remove(empty.c_str());

    // FXPC terpotong di tengah data.
    const std::string cut = tmpPath("cut", ".pcm");
    CHECK(writeMonoCache(cut, x));
    std::filesystem::resize_file(cut, static_cast<std::uintmax_t>(kPcmHeaderBytes) + 4000);
    err.clear();
    CHECK(!analyzeFile(cut.c_str(), 0, -1, true, &r, &err));
    CHECK(!err.empty());
    std::remove(cut.c_str());

    // WAV terpotong.
    const std::string wav = tmpPath("cutwav", ".wav");
    CHECK(writeWav(wav, x, x));
    std::filesystem::resize_file(wav, 44 + 4000);
    err.clear();
    CHECK(!analyzeFile(wav.c_str(), 0, -1, true, &r, &err));
    CHECK(!err.empty());
    std::remove(wav.c_str());

    // Sample rate di header bukan 48000.
    const std::string rate = tmpPath("rate", ".pcm");
    CHECK(writeMonoCache(rate, x));
    {
        std::fstream f(rate, std::ios::in | std::ios::out | std::ios::binary);
        f.seekp(12);
        const uint32_t r44 = 44100;
        f.write(reinterpret_cast<const char*>(&r44), 4);
    }
    err.clear();
    CHECK(!analyzeFile(rate.c_str(), 0, -1, true, &r, &err));
    CHECK(!err.empty());
    std::remove(rate.c_str());

    // Rentang tidak valid dan argumen kosong.
    const std::string ok = tmpPath("range", ".pcm");
    CHECK(writeMonoCache(ok, x));
    for (auto range : {std::pair<int64_t, int64_t>{-1, 100}, {500, 100}, {0, static_cast<int64_t>(x.size()) + 1}}) {
        err.clear();
        CHECK(!analyzeFile(ok.c_str(), range.first, range.second, true, &r, &err));
        CHECK(!err.empty());
    }
    CHECK(!analyzeFile(nullptr, 0, -1, true, &r, &err));
    CHECK(!analyzeFile(ok.c_str(), 0, -1, true, nullptr, &err));
    CHECK(!analyzeFile("/nonexistent/x", 0, -1, true, &r, nullptr));  // pointer galat boleh null
    std::remove(ok.c_str());
}

TEST(analyze_file_frame_range) {
    // Menganalisis [start, end) sama dengan menganalisis potongan itu saja.
    const std::vector<float> x = caseSignal("speech_x8");
    const std::string path = tmpPath("range_full", ".pcm"), part = tmpPath("range_part", ".pcm");
    CHECK(writeMonoCache(path, x));
    const int64_t start = 10000, end = 40000;
    const std::vector<float> slice(x.begin() + start, x.begin() + end);
    CHECK(writeMonoCache(part, slice));
    AnalysisResult a{}, b{};
    std::string err;
    CHECK(analyzeFile(path.c_str(), start, end, true, &a, &err));
    CHECK(analyzeFile(part.c_str(), 0, -1, true, &b, &err));
    CHECK_EQ(a.frames, end - start);
    CHECK_NEAR(a.lufs, b.lufs, 1e-9);
    CHECK_NEAR(a.peakDb, b.peakDb, 1e-9);
    CHECK_NEAR(a.noiseFloorDb, b.noiseFloorDb, 1e-9);
    CHECK_NEAR(a.roomToneDb, b.roomToneDb, 1e-9);
    // Rentang kosong: frame 0 dan nilai senyap, bukan galat.
    AnalysisResult e{};
    CHECK(analyzeFile(path.c_str(), 500, 500, true, &e, &err));
    CHECK_EQ(e.frames, 0);
    CHECK(e.lufs == -kInf);
    CHECK(e.peakDb == -kInf);
    CHECK_NEAR(e.noiseFloorDb, -120.0, 1e-9);
    std::remove(path.c_str());
    std::remove(part.c_str());
}

TEST(peak_uses_both_channels_and_ignores_nonfinite) {
    // Kiri senyap, kanan 0,5: puncak -6,02 dB. Sampel NaN atau tak hingga dibuang supaya auto-level tidak
    // menerapkan gain tak terhingga (Review Focus 6).
    std::vector<float> l(48000, 0.0f), r(48000, 0.0f);
    for (size_t i = 0; i < r.size(); ++i) r[i] = 0.5f * static_cast<float>(std::sin(0.05 * static_cast<double>(i)));
    r[1000] = 0.5f;
    const std::string wav = tmpPath("peak", ".wav");
    CHECK(writeWav(wav, l, r));
    AnalysisResult a{};
    std::string err;
    CHECK(analyzeFile(wav.c_str(), 0, -1, false, &a, &err));
    CHECK_NEAR(a.peakDb, -6.0206, 0.01);
    std::remove(wav.c_str());

    std::vector<float> x = caseSignal("speech_x8");
    const std::vector<float> clean = x;
    x[5000] = std::numeric_limits<float>::quiet_NaN();
    x[70000] = std::numeric_limits<float>::infinity();
    x[200000] = -std::numeric_limits<float>::infinity();
    const std::string pcm = tmpPath("nan", ".pcm"), pcmClean = tmpPath("nan_clean", ".pcm");
    CHECK(writeMonoCache(pcm, x));
    AnalysisResult n{}, c{};
    CHECK(analyzeFile(pcm.c_str(), 0, -1, true, &n, &err));
    CHECK(std::isfinite(n.lufs) && std::isfinite(n.peakDb) && std::isfinite(n.noiseFloorDb) && std::isfinite(n.roomToneDb));
    CHECK(writeMonoCache(pcmClean, clean));
    CHECK(analyzeFile(pcmClean.c_str(), 0, -1, true, &c, &err));
    CHECK_NEAR(n.lufs, c.lufs, 0.05);  // tiga sampel dari 384000 hampir tidak menggeser hasil
    std::remove(pcm.c_str());
    std::remove(pcmClean.c_str());
}
