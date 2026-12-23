// Langkah master sebelum ekspor: downmix mono, gain loudness, dan limiter true peak. Membaca WAV float 48 kHz
// (header 44 byte, 1 atau 2 kanal) dan menulis format yang sama. Berjalan per blok supaya pemanggil bisa berhenti
// kapan saja; keluaran ditulis ke "<out>.part" dan baru dipindah saat selesai.
#pragma once

#include <cstdint>
#include <cstdio>
#include <deque>
#include <string>
#include <utility>
#include <vector>

#include "../dsp/true_peak.h"

namespace engine {

struct MasterOptions {
    bool mono = false;
    double gainDb = 0.0;
    bool limit = false;
    double ceilingDb = -1.0;  // dBTP, dipakai bila limit
};

class MasterJob {
public:
    enum class Step { More, Done, Failed };

    MasterJob(std::string inPath, std::string outPath, const MasterOptions& options);
    ~MasterJob();  // membuang hasil sebagian bila belum selesai
    MasterJob(const MasterJob&) = delete;
    MasterJob& operator=(const MasterJob&) = delete;

    bool open(std::string* error);
    Step step(std::string* error);
    float progress() const;

private:
    // Limiter offline: gain ditentukan dari minimum berjalan selama lookahead, dihaluskan dengan rata-rata
    // selebar jendela yang sama (attack), lalu dilepas pelan (release).
    float limiterGain(float required);
    bool emit(float l, float r);
    bool feed(float l, float r);
    bool finishFile();
    void discard();

    std::string inPath_, outPath_, partPath_;
    MasterOptions options_;
    std::FILE* in_ = nullptr;
    std::FILE* out_ = nullptr;
    int inChannels_ = 0, outChannels_ = 0;
    int64_t frames_ = 0, read_ = 0, fed_ = 0, written_ = 0;
    float gain_ = 1.0f, ceiling_ = 1.0f;
    int latency_ = 0;
    TruePeakDetector peakL_, peakR_;
    float previousPeak_ = 0.0f;
    std::deque<std::pair<int64_t, float>> minimum_;
    std::vector<float> window_;
    size_t windowPos_ = 0;
    double windowSum_ = 0.0;
    int64_t gainIndex_ = 0;
    float envelope_ = 1.0f, release_ = 0.0f;
    std::vector<float> delayL_, delayR_;
    size_t delayPos_ = 0;
    std::vector<float> block_, outBlock_;
    bool done_ = false;
};

}  // namespace engine
