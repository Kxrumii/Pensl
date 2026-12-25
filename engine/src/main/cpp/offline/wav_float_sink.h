// Penulis WAV float 32-bit stereo 48 kHz. Menulis ke "<path>.part" lalu mengganti nama ke <path> saat finish(),
// sehingga berkas tujuan tidak pernah berisi hasil setengah jadi.
#pragma once

#include <cstdint>
#include <cstdio>
#include <string>
#include <vector>

#include "offline_renderer.h"

namespace engine {

class WavFloatSink : public FrameSink {
public:
    explicit WavFloatSink(const std::string& path);
    ~WavFloatSink() override;  // membuang hasil sebagian bila belum selesai

    bool write(const float* l, const float* r, int frames) override;
    bool finish() override;
    void abort() override;

private:
    bool writeHeader(uint64_t dataBytes);

    std::string path_, part_;
    std::FILE* file_ = nullptr;
    bool failed_ = false;
    bool done_ = false;
    uint64_t dataBytes_ = 0;
    std::vector<float> inter_;  // buffer interleaved 1024 frame, dialokasikan sekali
};

}  // namespace engine
