// Renderer offline: menjalankan EngineCore yang sama dengan jalur real-time, tetapi tanpa batas waktu
// (blok demi blok sampai sumber habis dan ekor efek terkuras). Dipakai untuk ekspor.
#pragma once

#include <atomic>
#include <cstdint>
#include <memory>
#include <string>

#include "../engine/engine_core.h"
#include "../graph/graph_desc.h"

namespace engine {

// Tujuan keluaran. write mengembalikan false bila gagal (mis. disk penuh).
class FrameSink {
public:
    virtual ~FrameSink() = default;
    virtual bool write(const float* l, const float* r, int frames) = 0;
    virtual bool finish() = 0;  // menyelesaikan dan menyimpan hasil; false bila gagal
    virtual void abort() = 0;   // membuang hasil sebagian (tidak boleh meninggalkan berkas)
};

struct RenderOptions {
    int64_t startFrame = 0;
    int64_t endFrame = -1;  // -1 = sampai akhir sumber
};

struct RenderResult {
    enum class Status { Ok, Cancelled, IoError, BadInput };
    Status status = Status::Ok;
    int64_t framesWritten = 0;
    std::string message;
};

// Jumlah frame yang ditulis selalu (endFrame - startFrame) + graphTailFrames(); latensi graf dibuang dari awal.
// `cancel` dan `progress` boleh nullptr. Pembatalan diperiksa tiap blok 1024 frame. Saat batal, galat I/O, atau
// masukan tidak valid, sink.abort() dipanggil.
RenderResult renderOffline(const GraphDesc& graph, std::unique_ptr<AudioSource> source, FrameSink& sink,
                           const RenderOptions& options, std::atomic<bool>* cancel, std::atomic<float>* progress);

}  // namespace engine
