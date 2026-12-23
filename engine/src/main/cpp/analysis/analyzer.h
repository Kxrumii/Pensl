// Pengukur analisis seluruh-sinyal: loudness terintegrasi (BS.1770-4), puncak, noise floor, dan room tone.
// Port dari LoudnessNormalizer dan NoiseFloorAnalyzer di :dsp. Bukan node: berjalan offline di luar thread audio,
// membaca berkas cache PCM (FXPC) atau WAV float hasil render per potongan, jadi memori O(durasi / 100 ms).
#pragma once

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

#include "../dsp/biquad.h"

namespace engine {

struct AnalysisResult {
    double lufs;          // loudness terintegrasi; -inf bila senyap atau semua blok di bawah gerbang
    double peakDb;        // puncak sampel terbesar kedua kanal; -inf bila <= 1e-12
    double noiseFloorDb;  // persentil 10 RMS jendela 200 ms setelah HPF 85 Hz; -120 bila kosong
    double roomToneDb;    // persentil 50 dari jendela yang sama
    int64_t frames;       // jumlah frame yang dianalisis
    double truePeakDb;    // puncak 4x oversampling kedua kanal bila diminta, selain itu sama dengan peakDb
};

// Pengukur loudness streaming (K-weighting BS.1770-4 @ 48 kHz, blok 400 ms hop 100 ms, gerbang -70 LUFS dan -10 LU).
// monoMode = true menganalisis sinyal mono (kedua kanal dirata-rata lebih dulu oleh pemanggil); false menjumlahkan
// daya kedua kanal (jumlah daya per kanal, ala BS.1770 stereo).
class LufsMeter {
public:
    explicit LufsMeter(bool monoMode);
    // r diabaikan bila monoMode.
    void process(const float* l, const float* r, size_t n);
    double result() const;

private:
    bool mono_;
    Biquad stage1_[2];
    Biquad stage2_[2];
    std::vector<double> hopSums_;  // jumlah kuadrat K-weighted per hop 100 ms (hop lengkap saja)
    double hop_ = 0.0;
    int hopCount_ = 0;
    double totalSumSq_ = 0.0;
    int64_t total_ = 0;
};

// Pengukur noise floor streaming pada sinyal mono: HPF 85 Hz (Butterworth orde 4), jendela 200 ms hop 100 ms.
class NoiseFloorMeter {
public:
    NoiseFloorMeter();
    void process(const float* mono, size_t n);
    double noiseFloorDb() const { return percentileDb(0.10); }
    double roomToneDb() const { return percentileDb(0.50); }

private:
    double percentileDb(double percentile) const;

    Biquad stage1_;
    Biquad stage2_;
    std::vector<double> hopSums_;
    double hop_ = 0.0;
    int hopCount_ = 0;
    double totalSumSq_ = 0.0;
    int64_t total_ = 0;
};

// Fungsi murni. r diabaikan bila monoMode (l dianggap sinyal mono). n = 0 menghasilkan -inf.
double measureIntegratedLufs(const float* l, const float* r, size_t n, bool monoMode);

// Menganalisis frame [startFrame, endFrame) dari berkas FXPC (mono atau stereo, 48 kHz) atau WAV float32 stereo
// atau mono 48 kHz berheader 44 byte (hasil WavFloatSink atau MasterJob). Berkas mono selalu diukur sebagai mono. endFrame < 0 = sampai akhir. monoMode = true: LUFS dihitung pada
// mid = (L + R) / 2 (identik dengan v1 untuk sumber dual-mono); false: jumlah daya per kanal. Noise floor dan room
// tone selalu pada mid. Mengembalikan false dan mengisi *error (bila tidak null) untuk berkas hilang, format salah,
// berkas terpotong, atau rentang tidak valid. measureTruePeak membuat analisis beberapa kali lebih lama, jadi
// hanya diminta oleh yang membutuhkannya.
bool analyzeFile(const char* path, int64_t startFrame, int64_t endFrame, bool monoMode, AnalysisResult* out,
                 std::string* error, bool measureTruePeak = false);

}  // namespace engine
