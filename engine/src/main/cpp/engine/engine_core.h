// Inti mesin: satu fungsi renderBlock yang dipakai callback Oboe dan renderer offline.
//
// Threading: satu thread kontrol (setGraph, setSource, setParam, transport, ...) dan satu thread audio
// (renderBlock). Semua serah-terima lewat pointer atomik dan antrean SPSC; thread audio tidak pernah
// mengalokasikan, membebaskan, atau mengunci. Objek yang dilepas thread audio dikembalikan lewat antrean
// pensiun dan dibebaskan oleh thread kontrol.
#pragma once

#include <atomic>
#include <cstdint>
#include <memory>
#include <vector>

#include "../core/constants.h"
#include "../core/smoothed_value.h"
#include "../core/spsc_queue.h"
#include "../graph/compiled_graph.h"
#include "../graph/graph_desc.h"

namespace engine {

// Sumber audio stereo 48 kHz. Semua metode, kecuali yang dinyatakan lain, dipanggil dari thread audio.
class AudioSource {
public:
    virtual ~AudioSource() = default;
    virtual int64_t totalFrames() const = 0;
    // Mengembalikan jumlah frame yang tersedia (boleh kurang dari diminta; 0 bila belum siap).
    virtual int read(float* l, float* r, int frames) = 0;
    virtual void seek(int64_t frame) = 0;
    // Loop tidak valid (start >= end, negatif, atau melewati akhir) diabaikan.
    virtual void setLoop(int64_t start, int64_t end) = 0;
    virtual void clearLoop() = 0;
    virtual bool eof() const = 0;
    virtual int64_t position() const = 0;
    // Mode blocking dipakai render offline: read menunggu data, tidak pernah mengembalikan sebagian.
    virtual void setBlocking(bool) = 0;
};

// Sumber dari memori, untuk tes dan potongan pendek.
class MemorySource : public AudioSource {
public:
    MemorySource(std::vector<float> l, std::vector<float> r);
    int64_t totalFrames() const override { return static_cast<int64_t>(l_.size()); }
    int read(float* l, float* r, int frames) override;
    void seek(int64_t frame) override;
    void setLoop(int64_t start, int64_t end) override;
    void clearLoop() override { loop_ = false; }
    bool eof() const override { return !loop_ && pos_ >= totalFrames(); }
    int64_t position() const override { return pos_; }
    void setBlocking(bool) override {}

private:
    std::vector<float> l_, r_;
    int64_t pos_ = 0;
    bool loop_ = false;
    int64_t loopStart_ = 0;
    int64_t loopEnd_ = 0;
};

struct Meters {
    float peakL = 0, peakR = 0;  // puncak sejak pembacaan terakhir
    float rmsL = 0, rmsR = 0;    // RMS potongan render terakhir
};

struct Stats {
    int64_t callbacks = 0;       // jumlah panggilan renderBlock
    float avgMicros = 0;
    float maxMicros = 0;
    int64_t underrunFrames = 0;  // frame yang diisi senyap karena sumber belum siap
};

class EngineCore {
public:
    EngineCore();
    // Thread audio harus sudah berhenti.
    ~EngineCore();

    // --- Thread kontrol ---
    // Mengkompilasi dan menyerahkan graf; diambil thread audio di awal potongan berikutnya (crossfade 960
    // frame dari graf lama, atau fade-in bila belum ada graf). Graf baru mulai dari keadaan kosong.
    bool setGraph(const GraphDesc& desc, GraphError* err);
    // Sumber dan graf berjalan lewat antrean pesan yang sama dengan parameter dan transport, jadi urutan
    // panggilan kontrol terjaga. false (dan objek dibuang) bila antrean penuh.
    bool setSource(std::unique_ptr<AudioSource> source);
    // Render offline: graf pertama langsung aktif tanpa fade-in dari senyap, supaya keluaran tepat sama dengan
    // hasil proses graf. Bawaannya false (pratinjau memakai fade-in 960 frame). Atur sebelum setGraph pertama.
    void setFirstGraphImmediate(bool immediate) { firstGraphImmediate_.store(immediate, std::memory_order_relaxed); }
    // Pesan ke thread audio; false bila antrean penuh. Nilai dibersihkan oleh node.
    bool setParam(int nodeId, int index, float value);
    bool setNodeBypass(int nodeId, bool bypass);
    bool setGlobalBypass(bool bypass);  // crossfade 960 frame ke sumber mentah, ditunda sebesar latensi graf aktif
    void play() { playing_.store(true, std::memory_order_relaxed); }
    void pause() { playing_.store(false, std::memory_order_relaxed); }
    bool seek(int64_t frame);
    bool setLoop(int64_t start, int64_t end);
    bool clearLoop();
    bool finished() const { return finished_.load(std::memory_order_relaxed); }
    int graphLatencyFrames() const { return latency_.load(std::memory_order_relaxed); }
    int graphTailFrames() const { return tail_.load(std::memory_order_relaxed); }
    int64_t positionFrames() const { return position_.load(std::memory_order_relaxed); }
    Meters meters();
    Stats stats() const;
    // Sebelum render dimulai: menyiapkan buffer capture untuk `frames` frame pertama keluaran. Mengembalikan false
    // (tanpa mengubah apa pun) bila renderBlock sudah pernah berjalan, karena buffer sedang ditulis thread audio.
    bool enableCapture(int frames);
    // Membaca frame capture berikutnya (interleaved L,R). Mengembalikan jumlah frame yang disalin.
    int readCapture(float* interleaved, int maxFrames);

    // --- Thread audio ---
    // `frames` boleh berapa pun; dipecah menjadi potongan <= kMaxBlock. Pemanggil memasang ScopedFlushToZero.
    void renderBlock(float* outL, float* outR, int frames);

private:
    struct Msg {
        int32_t kind;
        int32_t node;
        int32_t index;
        float value;
        int64_t a;
        int64_t b;
    };
    // kMsgGraph dan kMsgSource membawa pemilikan pointer di Msg::a.
    enum MsgKind : int32_t {
        kMsgParam,
        kMsgNodeBypass,
        kMsgGlobalBypass,
        kMsgSeek,
        kMsgSetLoop,
        kMsgClearLoop,
        kMsgGraph,
        kMsgSource
    };

    bool post(const Msg& m) { return msgs_.push(m); }
    void reclaim();
    void processChunk(float* outL, float* outR, int n);
    bool applyMessage(const Msg& m, bool& changed);  // false: belum bisa diproses (menunggu ruang pensiun)
    void adoptParked();
    void drainMessages();
    static void discard(const Msg& m);
    void publishGraphInfo();

    // Kontrol -> audio.
    SpscQueue<Msg, 1024> msgs_;
    std::atomic<bool> playing_{false};
    std::atomic<bool> firstGraphImmediate_{false};
    // Audio -> kontrol (pensiun).
    // Cukup besar untuk menampung semua pesan graf/sumber yang mungkin menunggu (antrean pesan 1023 slot),
    // sehingga thread audio tidak pernah tertahan menunggu thread kontrol mengosongkannya.
    SpscQueue<CompiledGraph*, 2048> graphRetire_;
    SpscQueue<AudioSource*, 2048> sourceRetire_;

    // Dimiliki thread audio.
    CompiledGraph* active_ = nullptr;
    CompiledGraph* incoming_ = nullptr;
    CompiledGraph* parked_ = nullptr;  // graf terbaru yang menunggu crossfade sebelumnya selesai
    Msg held_{};                        // pesan graf/sumber yang menunggu ruang di antrean pensiun
    bool haveHeld_ = false;
    int fadePos_ = 0;
    AudioSource* source_ = nullptr;
    SmoothedValue globalBypass_;
    bool sourceEnded_ = false;
    int64_t drained_ = 0;
    std::vector<float> srcL_, srcR_, aL_, aR_, bL_, bR_;
    // Jalur kering untuk bypass global: ring buffer sumber mentah supaya bisa ditunda sebesar latensi graf aktif.
    // Tanpa ini, memadukan keluaran graf (tertunda) dengan sumber (tidak tertunda) membentuk filter sisir.
    static constexpr int kDryCapacity = 16384;  // pangkat dua; > latensi graf + kMaxBlock
    std::vector<float> dryL_, dryR_, dlyL_, dlyR_;
    int64_t dryPos_ = 0;

    // Dipublikasikan audio -> kontrol.
    std::atomic<int> latency_{0};
    std::atomic<int> tail_{0};
    std::atomic<bool> finished_{false};
    std::atomic<int64_t> position_{0};
    std::atomic<float> peakL_{0}, peakR_{0}, rmsL_{0}, rmsR_{0};
    std::atomic<int64_t> callbacks_{0};
    std::atomic<int64_t> underrun_{0};
    std::atomic<int64_t> totalNanos_{0};
    std::atomic<float> maxMicros_{0};

    // Capture.
    std::vector<float> capture_;
    int captureCap_ = 0;
    std::atomic<int> captureWritten_{0};
    int captureRead_ = 0;
};

}  // namespace engine
