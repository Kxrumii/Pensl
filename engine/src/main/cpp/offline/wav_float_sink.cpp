#include "offline/wav_float_sink.h"

#include <cstring>

#include "core/constants.h"

namespace engine {

namespace {
constexpr int kBlockFrames = 1024;
constexpr uint32_t kHeaderBytes = 44;
constexpr uint64_t kMaxDataBytes = 0xFFFFFFFFull - 36;  // batas ukuran chunk RIFF 32-bit
}  // namespace

WavFloatSink::WavFloatSink(const std::string& path) : path_(path), part_(path + ".part") {
    inter_.assign(static_cast<size_t>(kBlockFrames) * 2, 0.0f);
    file_ = std::fopen(part_.c_str(), "wb");
    if (!file_ || !writeHeader(0)) failed_ = true;
}

WavFloatSink::~WavFloatSink() {
    if (!done_) abort();
}

bool WavFloatSink::writeHeader(uint64_t dataBytes) {
    unsigned char h[kHeaderBytes];
    auto put32 = [&](int o, uint32_t v) { std::memcpy(h + o, &v, 4); };
    auto put16 = [&](int o, uint16_t v) { std::memcpy(h + o, &v, 2); };
    std::memcpy(h, "RIFF", 4);
    put32(4, static_cast<uint32_t>(36 + dataBytes));
    std::memcpy(h + 8, "WAVE", 4);
    std::memcpy(h + 12, "fmt ", 4);
    put32(16, 16);
    put16(20, 3);  // WAVE_FORMAT_IEEE_FLOAT
    put16(22, 2);
    put32(24, static_cast<uint32_t>(kSampleRate));
    put32(28, static_cast<uint32_t>(kSampleRate) * 8);
    put16(32, 8);
    put16(34, 32);
    std::memcpy(h + 36, "data", 4);
    put32(40, static_cast<uint32_t>(dataBytes));
    return std::fwrite(h, 1, kHeaderBytes, file_) == kHeaderBytes;
}

bool WavFloatSink::write(const float* l, const float* r, int frames) {
    if (failed_ || done_ || !file_) return false;
    int pos = 0;
    while (pos < frames) {
        const int n = frames - pos < kBlockFrames ? frames - pos : kBlockFrames;
        if (dataBytes_ + static_cast<uint64_t>(n) * 8 > kMaxDataBytes) {
            failed_ = true;
            return false;
        }
        for (int i = 0; i < n; ++i) {
            inter_[static_cast<size_t>(2 * i)] = l[pos + i];
            inter_[static_cast<size_t>(2 * i + 1)] = r[pos + i];
        }
        const size_t count = static_cast<size_t>(n) * 2;
        if (std::fwrite(inter_.data(), sizeof(float), count, file_) != count) {
            failed_ = true;
            return false;
        }
        dataBytes_ += static_cast<uint64_t>(n) * 8;
        pos += n;
    }
    return true;
}

bool WavFloatSink::finish() {
    if (done_) return !failed_;
    bool ok = !failed_ && file_ != nullptr;
    if (ok) ok = std::fflush(file_) == 0 && std::fseek(file_, 0, SEEK_SET) == 0 && writeHeader(dataBytes_);
    if (file_) {
        ok = (std::fclose(file_) == 0) && ok;
        file_ = nullptr;
    }
    if (ok) ok = std::rename(part_.c_str(), path_.c_str()) == 0;
    if (!ok) std::remove(part_.c_str());
    failed_ = !ok;
    done_ = true;
    return ok;
}

void WavFloatSink::abort() {
    if (done_) return;
    if (file_) {
        std::fclose(file_);
        file_ = nullptr;
    }
    std::remove(part_.c_str());
    failed_ = true;
    done_ = true;
}

}  // namespace engine
