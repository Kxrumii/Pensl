#include "analyzer.h"

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <limits>

#include "../core/constants.h"
#include "../dsp/db_util.h"
#include "../dsp/true_peak.h"
#include "../io/pcm_cache.h"

namespace engine {

namespace {

constexpr double kInf = std::numeric_limits<double>::infinity();
constexpr double kAbsoluteGateLufs = -70.0;
constexpr double kSilenceMeanSquare = 1e-12;
constexpr int kHopFrames = 4800;      // 100 ms
constexpr int kBlockHops = 4;         // 400 ms
constexpr int kBlockFrames = kHopFrames * kBlockHops;
constexpr int kWindowHops = 2;        // 200 ms (jendela noise floor), hop 100 ms
constexpr int kWindowFrames = kHopFrames * kWindowHops;
constexpr double kDigitalSilenceDb = -105.0;
constexpr double kHpfCutoffHz = 85.0;
constexpr double kHpfQ1 = 0.541196100146197;
constexpr double kHpfQ2 = 1.3065629648763766;

double lufsOf(double meanSquare) { return -0.691 + 10.0 * std::log10(meanSquare); }

// Kotlin roundToInt: pembulatan ke bilangan bulat terdekat, seri ke arah positif.
int64_t roundHalfUp(double x) { return static_cast<int64_t>(std::floor(x + 0.5)); }

// Koefisien ITU-R BS.1770-4 pada 48 kHz (a0 = 1), sama dengan LoudnessNormalizer.createKWeightingFilters.
BiquadCoeffs kStage1() {
    BiquadCoeffs c;
    c.b0 = 1.53512485958697;
    c.b1 = -2.69169618940638;
    c.b2 = 1.19839281085285;
    c.a1 = -1.69065929318241;
    c.a2 = 0.73248077421585;
    return c;
}
BiquadCoeffs kStage2() {
    BiquadCoeffs c;
    c.b0 = 1.0;
    c.b1 = -2.0;
    c.b2 = 1.0;
    c.a1 = -1.99004745483398;
    c.a2 = 0.99007225036621;
    return c;
}

}  // namespace

// ---- LufsMeter ----

LufsMeter::LufsMeter(bool monoMode) : mono_(monoMode) {
    for (int c = 0; c < 2; ++c) {
        stage1_[c].set(kStage1());
        stage2_[c].set(kStage2());
    }
}

void LufsMeter::process(const float* l, const float* r, size_t n) {
    const int channels = mono_ ? 1 : 2;
    for (size_t i = 0; i < n; ++i) {
        double power = 0.0;
        for (int c = 0; c < channels; ++c) {
            const double x = (c == 0) ? static_cast<double>(l[i]) : static_cast<double>(r[i]);
            const double w = stage2_[c].process(stage1_[c].process(x));
            power += w * w;
        }
        hop_ += power;
        totalSumSq_ += power;
        if (++hopCount_ == kHopFrames) {
            hopSums_.push_back(hop_);
            hop_ = 0.0;
            hopCount_ = 0;
        }
    }
    total_ += static_cast<int64_t>(n);
}

double LufsMeter::result() const {
    if (total_ == 0) return -kInf;
    if (total_ < kBlockFrames) {
        // Terlalu pendek untuk satu blok: rata-rata seluruh sinyal tanpa gerbang (perilaku v1).
        const double ms = totalSumSq_ / static_cast<double>(total_);
        return ms <= kSilenceMeanSquare ? -kInf : lufsOf(ms);
    }
    const size_t blocks = hopSums_.size() >= static_cast<size_t>(kBlockHops) ? hopSums_.size() - (kBlockHops - 1) : 0;
    std::vector<double> powers;
    powers.reserve(blocks);
    for (size_t b = 0; b < blocks; ++b) {
        double sum = 0.0;
        for (int k = 0; k < kBlockHops; ++k) sum += hopSums_[b + static_cast<size_t>(k)];
        const double ms = sum / kBlockFrames;
        if (ms > kSilenceMeanSquare && lufsOf(ms) > kAbsoluteGateLufs) powers.push_back(ms);
    }
    if (powers.empty()) return -kInf;
    double total = 0.0;
    for (double p : powers) total += p;
    const double relativeThreshold = lufsOf(total / static_cast<double>(powers.size())) - 10.0;
    double gatedSum = 0.0;
    size_t gatedCount = 0;
    for (double p : powers) {
        if (lufsOf(p) > relativeThreshold) {
            gatedSum += p;
            ++gatedCount;
        }
    }
    if (gatedCount == 0) return -kInf;
    return lufsOf(gatedSum / static_cast<double>(gatedCount));
}

double measureIntegratedLufs(const float* l, const float* r, size_t n, bool monoMode) {
    LufsMeter m(monoMode);
    // Potongan 8192 frame: hasil tidak bergantung pada ukuran potongan.
    for (size_t pos = 0; pos < n; pos += 8192) {
        const size_t len = std::min<size_t>(8192, n - pos);
        m.process(l + pos, monoMode ? nullptr : r + pos, len);
    }
    return m.result();
}

// ---- NoiseFloorMeter ----

NoiseFloorMeter::NoiseFloorMeter() {
    stage1_.set(makeHighPass(kSampleRate, kHpfCutoffHz, kHpfQ1));
    stage2_.set(makeHighPass(kSampleRate, kHpfCutoffHz, kHpfQ2));
}

void NoiseFloorMeter::process(const float* mono, size_t n) {
    for (size_t i = 0; i < n; ++i) {
        const double y = stage2_.process(stage1_.process(static_cast<double>(mono[i])));
        const double sq = y * y;
        hop_ += sq;
        totalSumSq_ += sq;
        if (++hopCount_ == kHopFrames) {
            hopSums_.push_back(hop_);
            hop_ = 0.0;
            hopCount_ = 0;
        }
    }
    total_ += static_cast<int64_t>(n);
}

double NoiseFloorMeter::percentileDb(double percentile) const {
    if (total_ == 0) return -120.0;
    auto rmsDb = [](double sumSq, double count) { return 10.0 * std::log10(std::max(sumSq / count, kSilenceMeanSquare)); };
    if (total_ <= kWindowFrames) return rmsDb(totalSumSq_, static_cast<double>(total_));

    std::vector<double> all;
    const size_t windows = hopSums_.size() >= static_cast<size_t>(kWindowHops) ? hopSums_.size() - (kWindowHops - 1) : 0;
    all.reserve(windows);
    for (size_t w = 0; w < windows; ++w) all.push_back(rmsDb(hopSums_[w] + hopSums_[w + 1], kWindowFrames));

    std::vector<double> pool;
    for (double v : all)
        if (v > kDigitalSilenceDb) pool.push_back(v);
    if (pool.empty()) pool = all;
    if (pool.empty()) return -120.0;
    std::sort(pool.begin(), pool.end());
    int64_t idx = roundHalfUp(static_cast<double>(pool.size() - 1) * percentile);
    idx = std::min<int64_t>(std::max<int64_t>(idx, 0), static_cast<int64_t>(pool.size()) - 1);
    return pool[static_cast<size_t>(idx)];
}

// ---- Berkas ----

namespace {

struct FileFormat {
    int channels = 0;
    int64_t frames = 0;
    int64_t dataOffset = 0;
};

bool fail(std::string* error, const std::string& msg) {
    if (error) *error = msg;
    return false;
}

bool parseHeader(std::FILE* f, int64_t fileSize, FileFormat* fmt, std::string* error) {
    unsigned char h[44];
    const size_t got = std::fread(h, 1, sizeof(h), f);
    if (got >= 4 && std::memcmp(h, "FXPC", 4) == 0) {
        if (got < static_cast<size_t>(kPcmHeaderBytes)) return fail(error, "header cache PCM terpotong");
        uint32_t version, channels, rate;
        uint64_t frames;
        std::memcpy(&version, h + 4, 4);
        std::memcpy(&channels, h + 8, 4);
        std::memcpy(&rate, h + 12, 4);
        std::memcpy(&frames, h + 16, 8);
        if (version != kPcmVersion) return fail(error, "versi cache PCM tidak didukung");
        if (channels != 1 && channels != 2) return fail(error, "jumlah kanal cache PCM tidak didukung");
        if (rate != static_cast<uint32_t>(kSampleRate)) return fail(error, "sample rate bukan 48000 Hz");
        if (frames > (UINT64_MAX >> 4)) return fail(error, "jumlah frame di header cache PCM tidak masuk akal");
        const uint64_t bytes = frames * channels * 4;
        if (static_cast<uint64_t>(fileSize) < static_cast<uint64_t>(kPcmHeaderBytes) + bytes)
            return fail(error, "berkas cache PCM lebih pendek dari yang dijanjikan header");
        fmt->channels = static_cast<int>(channels);
        fmt->frames = static_cast<int64_t>(frames);
        fmt->dataOffset = kPcmHeaderBytes;
        return true;
    }
    if (got == sizeof(h) && std::memcmp(h, "RIFF", 4) == 0 && std::memcmp(h + 8, "WAVE", 4) == 0) {
        uint16_t format, channels, bits;
        uint32_t rate, dataSize;
        std::memcpy(&format, h + 20, 2);
        std::memcpy(&channels, h + 22, 2);
        std::memcpy(&rate, h + 24, 4);
        std::memcpy(&bits, h + 34, 2);
        std::memcpy(&dataSize, h + 40, 4);
        if (std::memcmp(h + 12, "fmt ", 4) != 0 || std::memcmp(h + 36, "data", 4) != 0)
            return fail(error, "WAV bukan format hasil render (header 44 byte)");
        if (format != 3 || bits != 32 || (channels != 1 && channels != 2)) return fail(error, "WAV harus float32 mono atau stereo");
        if (rate != static_cast<uint32_t>(kSampleRate)) return fail(error, "sample rate bukan 48000 Hz");
        if (static_cast<int64_t>(dataSize) + 44 > fileSize) return fail(error, "berkas WAV terpotong");
        fmt->channels = static_cast<int>(channels);
        fmt->frames = static_cast<int64_t>(dataSize / (channels * 4u));
        fmt->dataOffset = 44;
        return true;
    }
    return fail(error, "format berkas tidak dikenal (bukan FXPC atau WAV float)");
}

}  // namespace

bool analyzeFile(const char* path, int64_t startFrame, int64_t endFrame, bool monoMode, AnalysisResult* out,
                 std::string* error,
                 bool measureTruePeak) {
    if (path == nullptr || out == nullptr) return fail(error, "argumen kosong");
    std::FILE* f = std::fopen(path, "rb");
    if (!f) return fail(error, std::string("berkas tidak bisa dibuka: ") + path);
    struct Closer {
        std::FILE* f;
        ~Closer() { std::fclose(f); }
    } closer{f};

    if (fseeko(f, 0, SEEK_END) != 0) return fail(error, "berkas tidak bisa dibaca");
    const int64_t fileSize = ftello(f);
    if (fseeko(f, 0, SEEK_SET) != 0) return fail(error, "berkas tidak bisa dibaca");
    FileFormat fmt;
    if (!parseHeader(f, fileSize, &fmt, error)) return false;

    const int64_t end = endFrame < 0 ? fmt.frames : endFrame;
    if (startFrame < 0 || startFrame > end || end > fmt.frames) return fail(error, "rentang analisis tidak valid");

    const int64_t frameBytes = static_cast<int64_t>(fmt.channels) * 4;
    if (fseeko(f, static_cast<off_t>(fmt.dataOffset + startFrame * frameBytes), SEEK_SET) != 0)
        return fail(error, "berkas tidak bisa dibaca");

    const bool asMono = monoMode || fmt.channels == 1;
    LufsMeter lufs(asMono);
    NoiseFloorMeter floor;
    double peak = 0.0;
    TruePeakDetector truePeakL, truePeakR;
    float truePeak = 0.0f;

    constexpr int kChunk = 8192;
    std::vector<float> raw(static_cast<size_t>(kChunk) * 2);
    std::vector<float> l(kChunk), r(kChunk), mid(kChunk);
    int64_t done = 0;
    const int64_t total = end - startFrame;
    while (done < total) {
        const int n = static_cast<int>(std::min<int64_t>(kChunk, total - done));
        const size_t want = static_cast<size_t>(n) * static_cast<size_t>(fmt.channels);
        if (std::fread(raw.data(), sizeof(float), want, f) != want) return fail(error, "berkas terpotong saat dibaca");
        for (int i = 0; i < n; ++i) {
            if (fmt.channels == 1) {
                l[static_cast<size_t>(i)] = raw[static_cast<size_t>(i)];
                r[static_cast<size_t>(i)] = raw[static_cast<size_t>(i)];
            } else {
                l[static_cast<size_t>(i)] = raw[static_cast<size_t>(2 * i)];
                r[static_cast<size_t>(i)] = raw[static_cast<size_t>(2 * i + 1)];
            }
            // Sampel NaN atau tak hingga (berkas rusak) dianggap senyap supaya satu sampel buruk tidak meracuni
            // LUFS, puncak, atau noise floor, dan auto-level tidak pernah menerapkan gain tak hingga.
            if (!std::isfinite(l[static_cast<size_t>(i)])) l[static_cast<size_t>(i)] = 0.0f;
            if (!std::isfinite(r[static_cast<size_t>(i)])) r[static_cast<size_t>(i)] = 0.0f;
            const double a = std::fabs(static_cast<double>(l[static_cast<size_t>(i)]));
            const double b = std::fabs(static_cast<double>(r[static_cast<size_t>(i)]));
            if (a > peak) peak = a;
            if (b > peak) peak = b;
            if (measureTruePeak)
                truePeak = std::fmax(truePeak, std::fmax(truePeakL.push(l[static_cast<size_t>(i)]),
                                                         truePeakR.push(r[static_cast<size_t>(i)])));
            mid[static_cast<size_t>(i)] = static_cast<float>((static_cast<double>(l[static_cast<size_t>(i)]) +
                                                              static_cast<double>(r[static_cast<size_t>(i)])) * 0.5);
        }
        if (asMono) {
            lufs.process(mid.data(), nullptr, static_cast<size_t>(n));
        } else {
            lufs.process(l.data(), r.data(), static_cast<size_t>(n));
        }
        floor.process(mid.data(), static_cast<size_t>(n));
        done += n;
    }

    out->lufs = lufs.result();
    out->peakDb = peak > 1e-12 ? 20.0 * std::log10(peak) : -kInf;
    out->noiseFloorDb = floor.noiseFloorDb();
    out->roomToneDb = floor.roomToneDb();
    out->frames = total;
    // Ekor filter: sampel terakhir baru terbaca setelah beberapa sampel senyap.
    if (measureTruePeak) {
        for (int i = 0; i < TruePeakDetector::kDelay; ++i)
            truePeak = std::fmax(truePeak, std::fmax(truePeakL.push(0.0f), truePeakR.push(0.0f)));
        out->truePeakDb = truePeak > 1e-12f ? 20.0 * std::log10(static_cast<double>(truePeak)) : -kInf;
    } else {
        out->truePeakDb = out->peakDb;
    }
    return true;
}

}  // namespace engine
