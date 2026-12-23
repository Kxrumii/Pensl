#include "master.h"

#include <algorithm>
#include <cmath>
#include <cstring>

#include "../core/constants.h"

namespace engine {

namespace {
constexpr int kBlockFrames = 4096;
constexpr int kLookahead = 72;             // 1,5 ms
constexpr double kReleaseSeconds = 0.08;
constexpr double kMarginDb = 0.05;         // cadangan untuk perubahan gain di antara sampel
constexpr uint32_t kHeaderBytes = 44;
constexpr uint64_t kMaxDataBytes = 0xFFFFFFFFull - 36;

bool setError(std::string* error, const char* message) {
    if (error) *error = message;
    return false;
}

bool writeHeader(std::FILE* f, int channels, uint64_t dataBytes) {
    unsigned char h[kHeaderBytes];
    auto put32 = [&](int o, uint32_t v) { std::memcpy(h + o, &v, 4); };
    auto put16 = [&](int o, uint16_t v) { std::memcpy(h + o, &v, 2); };
    std::memcpy(h, "RIFF", 4);
    put32(4, static_cast<uint32_t>(36 + dataBytes));
    std::memcpy(h + 8, "WAVE", 4);
    std::memcpy(h + 12, "fmt ", 4);
    put32(16, 16);
    put16(20, 3);  // WAVE_FORMAT_IEEE_FLOAT
    put16(22, static_cast<uint16_t>(channels));
    put32(24, static_cast<uint32_t>(kSampleRate));
    put32(28, static_cast<uint32_t>(kSampleRate * channels * 4));
    put16(32, static_cast<uint16_t>(channels * 4));
    put16(34, 32);
    std::memcpy(h + 36, "data", 4);
    put32(40, static_cast<uint32_t>(dataBytes));
    return std::fwrite(h, 1, kHeaderBytes, f) == kHeaderBytes;
}

float finite(float x) { return std::isfinite(x) ? x : 0.0f; }
}  // namespace

MasterJob::MasterJob(std::string inPath, std::string outPath, const MasterOptions& options)
    : inPath_(std::move(inPath)), outPath_(std::move(outPath)), partPath_(outPath_ + ".part"), options_(options) {}

MasterJob::~MasterJob() {
    if (!done_) discard();
    if (in_) std::fclose(in_);
}

void MasterJob::discard() {
    if (out_) {
        std::fclose(out_);
        out_ = nullptr;
        std::remove(partPath_.c_str());
    }
}

bool MasterJob::open(std::string* error) {
    in_ = std::fopen(inPath_.c_str(), "rb");
    if (!in_) return setError(error, "berkas masukan tidak bisa dibuka");
    unsigned char h[kHeaderBytes];
    if (std::fread(h, 1, kHeaderBytes, in_) != kHeaderBytes || std::memcmp(h, "RIFF", 4) != 0 ||
        std::memcmp(h + 8, "WAVE", 4) != 0 || std::memcmp(h + 36, "data", 4) != 0)
        return setError(error, "masukan bukan WAV float");
    uint16_t format, channels, bits;
    uint32_t rate, dataBytes;
    std::memcpy(&format, h + 20, 2);
    std::memcpy(&channels, h + 22, 2);
    std::memcpy(&rate, h + 24, 4);
    std::memcpy(&bits, h + 34, 2);
    std::memcpy(&dataBytes, h + 40, 4);
    if (format != 3 || bits != 32 || (channels != 1 && channels != 2) || rate != static_cast<uint32_t>(kSampleRate))
        return setError(error, "masukan harus WAV float 48 kHz mono atau stereo");
    inChannels_ = channels;
    outChannels_ = options_.mono ? 1 : channels;
    frames_ = static_cast<int64_t>(dataBytes / (channels * 4u));

    gain_ = static_cast<float>(std::pow(10.0, options_.gainDb / 20.0));
    if (options_.limit) {
        ceiling_ = static_cast<float>(std::pow(10.0, (options_.ceilingDb - kMarginDb) / 20.0));
        latency_ = TruePeakDetector::kDelay + kLookahead - 1;
        window_.assign(kLookahead, 1.0f);
        windowSum_ = kLookahead;
        release_ = static_cast<float>(1.0 - std::exp(-1.0 / (kReleaseSeconds * kSampleRate)));
        delayL_.assign(static_cast<size_t>(latency_), 0.0f);
        delayR_.assign(static_cast<size_t>(latency_), 0.0f);
    }
    block_.resize(static_cast<size_t>(kBlockFrames) * static_cast<size_t>(inChannels_));
    outBlock_.reserve(static_cast<size_t>(kBlockFrames + 128) * 2);

    out_ = std::fopen(partPath_.c_str(), "wb");
    if (!out_ || !writeHeader(out_, outChannels_, 0)) return setError(error, "keluaran tidak bisa ditulis");
    return true;
}

float MasterJob::limiterGain(float required) {
    const int64_t i = gainIndex_++;
    while (!minimum_.empty() && minimum_.back().second >= required) minimum_.pop_back();
    minimum_.emplace_back(i, required);
    if (minimum_.front().first <= i - kLookahead) minimum_.pop_front();
    const float hold = minimum_.front().second;
    windowSum_ += static_cast<double>(hold) - static_cast<double>(window_[windowPos_]);
    window_[windowPos_] = hold;
    windowPos_ = (windowPos_ + 1) % window_.size();
    const float average = static_cast<float>(windowSum_ / kLookahead);
    envelope_ = average < envelope_ ? average : envelope_ + (average - envelope_) * release_;
    return envelope_;
}

bool MasterJob::emit(float l, float r) {
    if (outChannels_ == 1) {
        outBlock_.push_back(l);
    } else {
        outBlock_.push_back(l);
        outBlock_.push_back(r);
    }
    ++written_;
    return static_cast<uint64_t>(written_) * static_cast<uint64_t>(outChannels_) * 4 <= kMaxDataBytes;
}

// Satu frame masuk (sudah digain dan didownmix). Dengan limiter, frame keluarannya tertinggal latency_ frame.
bool MasterJob::feed(float l, float r) {
    if (!options_.limit) return emit(l, r);
    const float peak = std::fmax(peakL_.push(l), outChannels_ == 2 ? peakR_.push(r) : 0.0f);
    const float around = std::fmax(peak, previousPeak_);
    previousPeak_ = peak;
    const float gain = limiterGain(around > ceiling_ ? ceiling_ / around : 1.0f);
    const float oldL = delayL_[delayPos_], oldR = delayR_[delayPos_];
    delayL_[delayPos_] = l;
    delayR_[delayPos_] = r;
    delayPos_ = (delayPos_ + 1) % delayL_.size();
    if (fed_++ < latency_) return true;
    return emit(oldL * gain, oldR * gain);
}

bool MasterJob::finishFile() {
    const uint64_t bytes = static_cast<uint64_t>(written_) * static_cast<uint64_t>(outChannels_) * 4;
    if (std::fflush(out_) != 0 || std::fseek(out_, 0, SEEK_SET) != 0 || !writeHeader(out_, outChannels_, bytes))
        return false;
    const bool closed = std::fclose(out_) == 0;
    out_ = nullptr;
    if (!closed || std::rename(partPath_.c_str(), outPath_.c_str()) != 0) {
        std::remove(partPath_.c_str());
        return false;
    }
    done_ = true;
    return true;
}

float MasterJob::progress() const {
    return frames_ > 0 ? static_cast<float>(read_) / static_cast<float>(frames_) : 1.0f;
}

MasterJob::Step MasterJob::step(std::string* error) {
    if (done_) return Step::Done;
    if (!in_ || !out_) {
        setError(error, "pekerjaan master belum dibuka");
        return Step::Failed;
    }
    const int n = static_cast<int>(std::min<int64_t>(kBlockFrames, frames_ - read_));
    const size_t want = static_cast<size_t>(n) * static_cast<size_t>(inChannels_);
    if (n > 0 && std::fread(block_.data(), sizeof(float), want, in_) != want) {
        setError(error, "berkas masukan terpotong");
        discard();
        return Step::Failed;
    }
    outBlock_.clear();
    bool ok = true;
    for (int i = 0; i < n && ok; ++i) {
        float l = finite(block_[static_cast<size_t>(i * inChannels_)]);
        float r = inChannels_ == 2 ? finite(block_[static_cast<size_t>(2 * i + 1)]) : l;
        if (outChannels_ == 1) l = r = (l + r) * 0.5f;
        ok = feed(l * gain_, r * gain_);
    }
    read_ += n;
    const bool last = read_ >= frames_;
    // Sisa di dalam garis tunda didorong keluar dengan senyap.
    for (int i = 0; last && i < latency_ && ok; ++i) ok = feed(0.0f, 0.0f);
    if (ok && !outBlock_.empty())
        ok = std::fwrite(outBlock_.data(), sizeof(float), outBlock_.size(), out_) == outBlock_.size();
    if (ok && last) ok = finishFile();
    if (!ok) {
        setError(error, "gagal menulis keluaran");
        discard();
        return Step::Failed;
    }
    return last ? Step::Done : Step::More;
}

}  // namespace engine
