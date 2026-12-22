#include "io/chunked_file_source.h"

#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

#include <algorithm>
#include <chrono>
#include <cstring>

#include "io/pcm_cache.h"

namespace engine {

namespace {

bool preadAll(int fd, void* buf, size_t bytes, int64_t offset) {
    auto* p = static_cast<char*>(buf);
    size_t done = 0;
    while (done < bytes) {
        const ssize_t n = ::pread(fd, p + done, bytes - done, static_cast<off_t>(offset + static_cast<int64_t>(done)));
        if (n <= 0) return false;
        done += static_cast<size_t>(n);
    }
    return true;
}

void setError(std::string* error, const std::string& msg) {
    if (error) *error = msg;
}

}  // namespace

std::unique_ptr<ChunkedFileSource> ChunkedFileSource::open(const std::string& path, std::string* error) {
    const int fd = ::open(path.c_str(), O_RDONLY | O_CLOEXEC);
    if (fd < 0) {
        setError(error, "berkas tidak bisa dibuka: " + path);
        return nullptr;
    }
    unsigned char h[kPcmHeaderBytes];
    if (!preadAll(fd, h, sizeof(h), 0)) {
        ::close(fd);
        setError(error, "berkas lebih pendek dari header");
        return nullptr;
    }
    uint32_t version, channels, rate;
    uint64_t frames;
    std::memcpy(&version, h + 4, 4);
    std::memcpy(&channels, h + 8, 4);
    std::memcpy(&rate, h + 12, 4);
    std::memcpy(&frames, h + 16, 8);
    if (std::memcmp(h, "FXPC", 4) != 0) {
        ::close(fd);
        setError(error, "magic salah");
        return nullptr;
    }
    if (version != kPcmVersion) {
        ::close(fd);
        setError(error, "versi format tidak didukung");
        return nullptr;
    }
    if (channels != 1 && channels != 2) {
        ::close(fd);
        setError(error, "jumlah kanal harus 1 atau 2");
        return nullptr;
    }
    if (rate != static_cast<uint32_t>(kSampleRate)) {
        ::close(fd);
        setError(error, "sample rate harus 48000");
        return nullptr;
    }
    struct stat st;
    // Batas atas frames dijaga supaya perkalian ukuran tidak melimpah pada header yang rusak.
    if (::fstat(fd, &st) != 0 || frames > (static_cast<uint64_t>(1) << 40)) {
        ::close(fd);
        setError(error, "header tidak masuk akal");
        return nullptr;
    }
    const uint64_t need = static_cast<uint64_t>(kPcmHeaderBytes) + frames * channels * sizeof(float);
    if (static_cast<uint64_t>(st.st_size) < need) {
        ::close(fd);
        setError(error, "berkas terpotong: ukuran kurang dari yang dijanjikan header");
        return nullptr;
    }

    std::unique_ptr<ChunkedFileSource> s(new ChunkedFileSource());
    s->fd_ = fd;
    s->channels_ = static_cast<int>(channels);
    s->total_ = static_cast<int64_t>(frames);
    for (int i = 0; i < kChunkCount; ++i) {
        auto c = std::make_unique<Chunk>();
        c->l.assign(kChunkFrames, 0.0f);
        c->r.assign(kChunkFrames, 0.0f);
        s->free_.push(c.get());
        s->pool_.push_back(std::move(c));
    }
    s->reader_ = std::thread([raw = s.get()] { raw->readerMain(); });
    return s;
}

ChunkedFileSource::~ChunkedFileSource() {
    stop_.store(true);
    if (reader_.joinable()) reader_.join();
    if (fd_ >= 0) ::close(fd_);
}

bool ChunkedFileSource::waitReady(int timeoutMs) {
    if (total_ == 0) return true;
    const auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    while (produced_.load() == 0) {
        if (std::chrono::steady_clock::now() >= deadline) return false;
        std::this_thread::sleep_for(std::chrono::microseconds(200));
    }
    return true;
}

// ---- Thread pembaca ----

void ChunkedFileSource::readerMain() {
    uint64_t myGen = ~static_cast<uint64_t>(0);  // paksa sinkron pada iterasi pertama
    int64_t readPos = 0;
    bool loop = false;
    int64_t loopStart = 0, loopEnd = 0;
    Chunk* held = nullptr;
    std::vector<float> raw(static_cast<size_t>(kChunkFrames) * 2);

    while (!stop_.load(std::memory_order_acquire)) {
        const int delay = readerDelayMicros_.load();
        if (readerPaused_.load() || delay > 0) {
            std::this_thread::sleep_for(std::chrono::microseconds(readerPaused_.load() ? 500 : delay));
            if (readerPaused_.load()) continue;
        }
        const uint64_t g = gen_.load(std::memory_order_acquire);
        if (g != myGen) {
            myGen = g;
            readPos = reqPos_.load(std::memory_order_relaxed);
            loop = reqLoop_.load(std::memory_order_relaxed);
            loopStart = reqLoopStart_.load(std::memory_order_relaxed);
            loopEnd = reqLoopEnd_.load(std::memory_order_relaxed);
        }
        if (loop && readPos >= loopEnd) readPos = loopStart;
        const int64_t end = loop ? loopEnd : total_;
        if (readPos >= end) {  // akhir berkas: tunggu seek atau loop baru
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
            continue;
        }
        if (!held && !free_.pop(held)) {
            // Ring 16 chunk = ~2,7 detik, jadi polling 5 ms cukup untuk streaming dan jauh lebih hemat daripada 0,5 ms.
            // Disetel 2 ms sempat dicoba dan tidak mengubah hasil ukur di HP: 512 frame senyap di awal play setelah
            // setLoop/seek berasal dari isi ulang ring setelah generasi baru, bukan dari interval polling.
            std::this_thread::sleep_for(std::chrono::milliseconds(5));
            continue;
        }
        Chunk* c = held;
        const int n = static_cast<int>(std::min<int64_t>(kChunkFrames, end - readPos));
        const size_t bytesPerFrame = static_cast<size_t>(channels_) * sizeof(float);
        const int64_t off = kPcmHeaderBytes + readPos * static_cast<int64_t>(bytesPerFrame);
        const bool ok = preadAll(fd_, raw.data(), static_cast<size_t>(n) * bytesPerFrame, off);
        if (!ok) std::fill(raw.begin(), raw.begin() + static_cast<size_t>(n) * channels_, 0.0f);  // berkas menyusut
        if (channels_ == 1) {
            std::memcpy(c->l.data(), raw.data(), static_cast<size_t>(n) * sizeof(float));
            std::memcpy(c->r.data(), raw.data(), static_cast<size_t>(n) * sizeof(float));
        } else {
            for (int i = 0; i < n; ++i) {
                c->l[i] = raw[2 * i];
                c->r[i] = raw[2 * i + 1];
            }
        }
        c->start = readPos;
        c->frames = n;
        c->gen = myGen;
        held = nullptr;
        full_.push(c);  // free_ + full_ memuat paling banyak 16 chunk, jadi tidak pernah penuh (kapasitas 31)
        produced_.fetch_add(1, std::memory_order_relaxed);
        readPos += n;
        if (loop && readPos >= loopEnd) readPos = loopStart;
    }
}

// ---- Thread audio ----

void ChunkedFileSource::bumpGeneration() {
    releaseCurrent();
    reqPos_.store(pos_, std::memory_order_relaxed);
    reqLoop_.store(loop_, std::memory_order_relaxed);
    reqLoopStart_.store(loopStart_, std::memory_order_relaxed);
    reqLoopEnd_.store(loopEnd_, std::memory_order_relaxed);
    audioGen_ = gen_.fetch_add(1, std::memory_order_release) + 1;
}

void ChunkedFileSource::releaseCurrent() {
    if (cur_) {
        free_.push(cur_);
        cur_ = nullptr;
        curOff_ = 0;
    }
}

bool ChunkedFileSource::takeChunk() {
    Chunk* c = nullptr;
    while (full_.pop(c)) {
        if (c->gen == audioGen_) {
            cur_ = c;
            curOff_ = 0;
            return true;
        }
        free_.push(c);  // generasi lama
    }
    return false;
}

void ChunkedFileSource::seek(int64_t frame) {
    pos_ = std::min(std::max<int64_t>(frame, 0), total_);
    // Dengan loop aktif, posisi di luar [start, end) melanjutkan dari awal loop (sama dengan MemorySource);
    // pembaca membungkus bacaannya dengan cara yang sama, jadi posisi dan data tetap sejalan.
    if (loop_ && pos_ >= loopEnd_) pos_ = loopStart_;
    bumpGeneration();
}

void ChunkedFileSource::setLoop(int64_t start, int64_t end) {
    if (start < 0 || end <= start || end > total_) return;
    loop_ = true;
    loopStart_ = start;
    loopEnd_ = end;
    if (pos_ >= loopEnd_) pos_ = loopStart_;
    bumpGeneration();
}

void ChunkedFileSource::clearLoop() {
    if (!loop_) return;
    loop_ = false;
    bumpGeneration();
}

int ChunkedFileSource::read(float* l, float* r, int frames) {
    int done = 0;
    while (done < frames) {
        if (eof()) break;
        if (!cur_ && !takeChunk()) {
            if (!blocking_) break;
            std::this_thread::sleep_for(std::chrono::microseconds(100));
            continue;
        }
        const int n = std::min(frames - done, cur_->frames - curOff_);
        std::memcpy(l + done, cur_->l.data() + curOff_, static_cast<size_t>(n) * sizeof(float));
        std::memcpy(r + done, cur_->r.data() + curOff_, static_cast<size_t>(n) * sizeof(float));
        curOff_ += n;
        pos_ += n;
        done += n;
        if (curOff_ >= cur_->frames) {
            releaseCurrent();
            if (loop_ && pos_ >= loopEnd_) pos_ = loopStart_;
        }
    }
    return done;
}

}  // namespace engine
