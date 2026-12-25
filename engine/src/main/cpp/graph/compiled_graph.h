// Graf yang sudah dikompilasi: urutan eksekusi tetap, buffer terprealokasi, kompensasi latensi, bypass.
// Dipakai identik oleh jalur real-time dan offline. `process` tidak mengalokasikan memori.
#pragma once

#include <atomic>
#include <map>
#include <memory>
#include <vector>

#include "../core/constants.h"
#include "../core/smoothed_value.h"
#include "graph_desc.h"
#include "node.h"

namespace engine {

class CompiledGraph {
public:
    // Memvalidasi, memangkas node yang tidak menuju Output, dan mengalokasikan semuanya.
    // Mengembalikan nullptr dan mengisi *err (boleh nullptr) bila graf tidak valid.
    static std::unique_ptr<CompiledGraph> compile(const GraphDesc& desc, GraphError* err);

    ~CompiledGraph();

    // Membersihkan keadaan semua node dan jalur tunda; parameter dan bypass dipasang tanpa ramp.
    void reset();

    // `frames` boleh berapa pun; dipecah internal menjadi potongan <= kMaxBlock.
    void process(const float* srcL, const float* srcR, float* outL, float* outR, int frames);

    // Latensi kumulatif ke Output, dan frame ekor tambahan setelah sumber berhenti (jalur seri dijumlah,
    // cabang paralel diambil yang terpanjang). Ekor dihitung ulang saat parameter berubah.
    int latencyFrames() const { return latency_; }
    int tailFrames() const { return tail_.load(std::memory_order_relaxed); }

    // false bila id tidak dikenal, node adalah Source/Output, atau indeks parameter di luar rentang.
    // Node yang dipangkas menerima true tetapi tidak berpengaruh.
    bool setParam(int nodeId, int index, float value);
    // Bypass memakai crossfade 480 frame. Node tetap diproses supaya keadaannya hangat saat bypass dilepas.
    bool setNodeBypass(int nodeId, bool bypass);

private:
    struct Buf {
        std::vector<float> l, r;
        void alloc() {
            l.assign(kMaxBlock, 0.0f);
            r.assign(kMaxBlock, 0.0f);
        }
    };
    struct DelayLine {
        int n = 0;
        int pos = 0;
        std::vector<float> l, r;
        void alloc(int frames) {
            n = frames;
            pos = 0;
            l.assign(static_cast<size_t>(frames), 0.0f);
            r.assign(static_cast<size_t>(frames), 0.0f);
        }
        void clear() {
            std::fill(l.begin(), l.end(), 0.0f);
            std::fill(r.begin(), r.end(), 0.0f);
            pos = 0;
        }
        void run(const float* inL, const float* inR, float* outL, float* outR, int frames);
    };
    // Penunjuk sumber masukan: indeks langkah (>= 0), atau salah satu nilai khusus.
    static constexpr int kSrcSilence = -1;
    static constexpr int kSrcInput = -2;  // masukan dari sumber audio (bukan NodeType::kSource)
    struct Step {
        int32_t id = 0;
        std::unique_ptr<Node> node;
        int maxIn = 1;
        int src[kMaxMixInputs] = {kSrcSilence, kSrcSilence, kSrcSilence, kSrcSilence};
        int compDelay[kMaxMixInputs] = {0, 0, 0, 0};
        DelayLine comp[kMaxMixInputs];
        Buf compBuf[kMaxMixInputs];
        Buf out;
        Buf bypassBuf;
        DelayLine bypassDelay;  // tunda sebesar latensi node, hanya bila latensi > 0
        SmoothedValue bypass;   // 0 = diproses, 1 = diteruskan
        int cumTail = 0;
    };

    CompiledGraph() = default;
    void processChunk(const float* srcL, const float* srcR, float* outL, float* outR, int frames);
    void resolve(int src, const float* srcL, const float* srcR, const float*& l, const float*& r) const;
    void recomputeTail();

    std::vector<std::unique_ptr<Step>> steps_;
    std::map<int32_t, int> idToStep_;  // >= 0 langkah; kPruned atau kEndpoint
    static constexpr int kPruned = -1;
    static constexpr int kEndpoint = -2;
    int outputSrc_ = kSrcSilence;
    int latency_ = 0;
    std::atomic<int> tail_{0};
    std::vector<float> zero_;
    Buf clean_;  // salinan sumber yang sampel tidak berhingganya sudah dinolkan
};

}  // namespace engine
