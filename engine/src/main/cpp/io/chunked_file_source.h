// Sumber audio dari berkas cache PCM. Satu thread pembaca mengisi ring 16 chunk @ 8192 frame; thread audio
// hanya mengambil chunk jadi dari antrean SPSC (tanpa kunci, tanpa alokasi, tanpa I/O).
//
// Seek dan setLoop menaikkan nomor generasi. Chunk membawa generasi saat dibaca; thread audio membuang chunk
// generasi lama dengan mengembalikannya ke antrean bebas. Semua metode AudioSource dipanggil dari satu
// thread (thread audio); thread pembaca hanya membaca permintaan lewat atomik.
#pragma once

#include <atomic>
#include <cstdint>
#include <memory>
#include <string>
#include <thread>
#include <vector>

#include "../core/spsc_queue.h"
#include "../engine/engine_core.h"

namespace engine {

class ChunkedFileSource : public AudioSource {
public:
    static constexpr int kChunkFrames = 8192;
    static constexpr int kChunkCount = 16;

    // Mengembalikan nullptr dan mengisi *error bila berkas hilang, magic/versi/jumlah kanal salah,
    // sample rate bukan 48000, atau ukurannya lebih pendek dari yang dijanjikan header.
    static std::unique_ptr<ChunkedFileSource> open(const std::string& path, std::string* error);

    // Menunggu chunk pertama siap (atau berkas kosong). false bila lewat batas waktu.
    bool waitReady(int timeoutMs);

    ~ChunkedFileSource() override;

    int64_t totalFrames() const override { return total_; }
    int read(float* l, float* r, int frames) override;
    void seek(int64_t frame) override;
    void setLoop(int64_t start, int64_t end) override;
    void clearLoop() override;
    bool eof() const override { return !loop_ && pos_ >= total_; }
    int64_t position() const override { return pos_; }
    void setBlocking(bool b) override { blocking_ = b; }

    // Kait uji: memperlambat atau menghentikan thread pembaca, dan menghitung chunk yang sudah diproduksi.
    void testSetReaderDelayMicros(int micros) { readerDelayMicros_.store(micros); }
    void testPauseReader(bool paused) { readerPaused_.store(paused); }
    int64_t testChunksProduced() const { return produced_.load(); }

private:
    struct Chunk {
        std::vector<float> l, r;
        int64_t start = 0;
        int frames = 0;
        uint64_t gen = 0;
    };

    ChunkedFileSource() = default;
    void readerMain();
    void bumpGeneration();
    void releaseCurrent();
    bool takeChunk();

    int fd_ = -1;
    int channels_ = 2;
    int64_t total_ = 0;

    std::vector<std::unique_ptr<Chunk>> pool_;
    SpscQueue<Chunk*, 32> free_;  // produsen: thread audio (dan konstruktor sebelum thread jalan); konsumen: pembaca
    SpscQueue<Chunk*, 32> full_;  // produsen: pembaca; konsumen: thread audio

    // Permintaan dari thread audio ke pembaca. Medan ditulis dulu, lalu gen_ dinaikkan (release).
    std::atomic<uint64_t> gen_{0};
    std::atomic<int64_t> reqPos_{0};
    std::atomic<bool> reqLoop_{false};
    std::atomic<int64_t> reqLoopStart_{0};
    std::atomic<int64_t> reqLoopEnd_{0};

    std::atomic<bool> stop_{false};
    std::atomic<int> readerDelayMicros_{0};
    std::atomic<bool> readerPaused_{false};
    std::atomic<int64_t> produced_{0};
    std::thread reader_;

    // Keadaan thread audio.
    int64_t pos_ = 0;
    bool loop_ = false;
    int64_t loopStart_ = 0;
    int64_t loopEnd_ = 0;
    bool blocking_ = false;
    uint64_t audioGen_ = 0;
    Chunk* cur_ = nullptr;
    int curOff_ = 0;
};

}  // namespace engine
