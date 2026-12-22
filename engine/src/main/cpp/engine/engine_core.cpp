#include "engine_core.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstring>

namespace engine {

// ---- MemorySource ----

MemorySource::MemorySource(std::vector<float> l, std::vector<float> r) : l_(std::move(l)), r_(std::move(r)) {
    if (r_.size() != l_.size()) r_.resize(l_.size(), 0.0f);
}

int MemorySource::read(float* l, float* r, int frames) {
    int done = 0;
    while (done < frames) {
        const int64_t end = loop_ ? loopEnd_ : totalFrames();
        if (pos_ >= end) {
            if (!loop_) break;
            pos_ = loopStart_;
            continue;
        }
        const int n = static_cast<int>(std::min<int64_t>(frames - done, end - pos_));
        std::memcpy(l + done, l_.data() + pos_, static_cast<size_t>(n) * sizeof(float));
        std::memcpy(r + done, r_.data() + pos_, static_cast<size_t>(n) * sizeof(float));
        pos_ += n;
        done += n;
        if (loop_ && pos_ >= loopEnd_) pos_ = loopStart_;
    }
    return done;
}

void MemorySource::seek(int64_t frame) { pos_ = std::min(std::max<int64_t>(frame, 0), totalFrames()); }

void MemorySource::setLoop(int64_t start, int64_t end) {
    if (start < 0 || end <= start || end > totalFrames()) return;
    loop_ = true;
    loopStart_ = start;
    loopEnd_ = end;
}

// ---- EngineCore ----

EngineCore::EngineCore() {
    srcL_.assign(kMaxBlock, 0.0f);
    srcR_.assign(kMaxBlock, 0.0f);
    aL_.assign(kMaxBlock, 0.0f);
    aR_.assign(kMaxBlock, 0.0f);
    bL_.assign(kMaxBlock, 0.0f);
    bR_.assign(kMaxBlock, 0.0f);
    dryL_.assign(kDryCapacity, 0.0f);
    dryR_.assign(kDryCapacity, 0.0f);
    dlyL_.assign(kMaxBlock, 0.0f);
    dlyR_.assign(kMaxBlock, 0.0f);
    globalBypass_.reset(0.0f);
}

EngineCore::~EngineCore() {
    reclaim();
    delete active_;
    delete incoming_;
    delete parked_;
    delete source_;
    // Pesan yang belum diproses thread audio masih memiliki graf/sumber.
    if (haveHeld_) discard(held_);
    Msg m;
    while (msgs_.pop(m)) discard(m);
}

void EngineCore::discard(const Msg& m) {
    if (m.kind == kMsgGraph) delete reinterpret_cast<CompiledGraph*>(static_cast<intptr_t>(m.a));
    if (m.kind == kMsgSource) delete reinterpret_cast<AudioSource*>(static_cast<intptr_t>(m.a));
}

void EngineCore::reclaim() {
    CompiledGraph* g;
    while (graphRetire_.pop(g)) delete g;
    AudioSource* s;
    while (sourceRetire_.pop(s)) delete s;
}

bool EngineCore::setGraph(const GraphDesc& desc, GraphError* err) {
    std::unique_ptr<CompiledGraph> g = CompiledGraph::compile(desc, err);
    if (!g) return false;
    reclaim();
    const int latency = g->latencyFrames();  // dibaca sebelum g diserahkan ke thread audio
    const int tail = g->tailFrames();
    // Lewat antrean pesan: urutan terhadap setParam/seek yang menyusul terjamin.
    if (!post({kMsgGraph, 0, 0, 0.0f, static_cast<int64_t>(reinterpret_cast<intptr_t>(g.get())), 0})) {
        if (err) *err = GraphError::QueueFull;
        return false;  // g dibebaskan unique_ptr
    }
    // Info graf terbaru langsung tersedia untuk thread kontrol; thread audio menyamakannya saat graf aktif.
    // Hanya setelah pesan diterima: graf yang ditolak tidak boleh mengubah info yang dipublikasikan.
    latency_.store(latency, std::memory_order_relaxed);
    tail_.store(tail, std::memory_order_relaxed);
    g.release();
    return true;
}

bool EngineCore::setSource(std::unique_ptr<AudioSource> source) {
    reclaim();
    if (!source) return false;
    if (!post({kMsgSource, 0, 0, 0.0f, static_cast<int64_t>(reinterpret_cast<intptr_t>(source.get())), 0})) return false;
    source.release();
    return true;
}

bool EngineCore::setParam(int nodeId, int index, float value) {
    return post({kMsgParam, nodeId, index, value, 0, 0});
}
bool EngineCore::setNodeBypass(int nodeId, bool bypass) {
    return post({kMsgNodeBypass, nodeId, bypass ? 1 : 0, 0.0f, 0, 0});
}
bool EngineCore::setGlobalBypass(bool bypass) { return post({kMsgGlobalBypass, 0, 0, bypass ? 1.0f : 0.0f, 0, 0}); }
bool EngineCore::seek(int64_t frame) { return post({kMsgSeek, 0, 0, 0.0f, frame, 0}); }
bool EngineCore::setLoop(int64_t start, int64_t end) { return post({kMsgSetLoop, 0, 0, 0.0f, start, end}); }
bool EngineCore::clearLoop() { return post({kMsgClearLoop, 0, 0, 0.0f, 0, 0}); }

Meters EngineCore::meters() {
    Meters m;
    m.peakL = peakL_.exchange(0.0f, std::memory_order_relaxed);
    m.peakR = peakR_.exchange(0.0f, std::memory_order_relaxed);
    m.rmsL = rmsL_.load(std::memory_order_relaxed);
    m.rmsR = rmsR_.load(std::memory_order_relaxed);
    return m;
}

Stats EngineCore::stats() const {
    Stats s;
    s.callbacks = callbacks_.load(std::memory_order_relaxed);
    s.underrunFrames = underrun_.load(std::memory_order_relaxed);
    s.maxMicros = maxMicros_.load(std::memory_order_relaxed);
    s.avgMicros = s.callbacks > 0
                      ? static_cast<float>(static_cast<double>(totalNanos_.load(std::memory_order_relaxed)) /
                                           1000.0 / static_cast<double>(s.callbacks))
                      : 0.0f;
    return s;
}

bool EngineCore::enableCapture(int frames) {
    if (callbacks_.load(std::memory_order_acquire) > 0) return false;
    capture_.assign(static_cast<size_t>(std::max(frames, 0)) * 2, 0.0f);
    captureCap_ = std::max(frames, 0);
    captureRead_ = 0;
    captureWritten_.store(0, std::memory_order_release);
    return true;
}

int EngineCore::readCapture(float* interleaved, int maxFrames) {
    const int written = captureWritten_.load(std::memory_order_acquire);
    const int n = std::max(0, std::min(maxFrames, written - captureRead_));
    if (n > 0) {
        std::memcpy(interleaved, capture_.data() + static_cast<size_t>(captureRead_) * 2,
                    static_cast<size_t>(n) * 2 * sizeof(float));
        captureRead_ += n;
    }
    return n;
}

// ---- Thread audio ----

void EngineCore::publishGraphInfo() {
    CompiledGraph* g = parked_ ? parked_ : (incoming_ ? incoming_ : active_);
    latency_.store(g ? g->latencyFrames() : 0, std::memory_order_relaxed);
    tail_.store(g ? g->tailFrames() : 0, std::memory_order_relaxed);
}

// Graf terbaru yang menunggu mulai dipakai setelah crossfade sebelumnya selesai dan ada ruang pensiun.
void EngineCore::adoptParked() {
    if (parked_ == nullptr || incoming_ != nullptr) return;
    if (active_ != nullptr && !graphRetire_.canPush()) return;
    CompiledGraph* g = parked_;
    parked_ = nullptr;
    // Tanpa reset: compile() sudah mereset, dan parameter yang tiba selagi menunggu sudah diterapkan ke g.
    if (active_ == nullptr && firstGraphImmediate_.load(std::memory_order_relaxed)) {
        active_ = g;  // tanpa crossfade: graf pertama langsung aktif
    } else {
        incoming_ = g;
        fadePos_ = 0;
    }
    publishGraphInfo();
}

bool EngineCore::applyMessage(const Msg& m, bool& changed) {
    switch (m.kind) {
        case kMsgGraph: {
            auto* g = reinterpret_cast<CompiledGraph*>(static_cast<intptr_t>(m.a));
            if (parked_ != nullptr) {  // graf yang menunggu digantikan; yang lama dikembalikan ke thread kontrol
                if (!graphRetire_.canPush()) return false;
                graphRetire_.push(parked_);
            }
            parked_ = g;
            changed = true;
            return true;
        }
        case kMsgSource: {
            auto* s = reinterpret_cast<AudioSource*>(static_cast<intptr_t>(m.a));
            if (source_ != nullptr) {
                if (!sourceRetire_.canPush()) return false;
                sourceRetire_.push(source_);
            }
            source_ = s;
            sourceEnded_ = false;
            drained_ = 0;
            finished_.store(false, std::memory_order_relaxed);
            return true;
        }
        case kMsgParam:
            if (active_) active_->setParam(m.node, m.index, m.value);
            if (incoming_) incoming_->setParam(m.node, m.index, m.value);
            if (parked_) parked_->setParam(m.node, m.index, m.value);
            changed = true;
            return true;
        case kMsgNodeBypass:
            if (active_) active_->setNodeBypass(m.node, m.index != 0);
            if (incoming_) incoming_->setNodeBypass(m.node, m.index != 0);
            if (parked_) parked_->setNodeBypass(m.node, m.index != 0);
            return true;
        case kMsgGlobalBypass:
            globalBypass_.setTarget(m.value > 0.5f ? 1.0f : 0.0f, kCrossfadeFrames);
            return true;
        case kMsgSeek:
            if (source_) {
                source_->seek(m.a);
                sourceEnded_ = false;
                drained_ = 0;
                finished_.store(false, std::memory_order_relaxed);
            }
            return true;
        case kMsgSetLoop:
            if (source_) source_->setLoop(m.a, m.b);
            return true;
        case kMsgClearLoop:
            if (source_) source_->clearLoop();
            return true;
        default:
            return true;
    }
}

void EngineCore::drainMessages() {
    bool changed = false;
    for (;;) {
        Msg m;
        if (haveHeld_) {
            m = held_;
        } else if (!msgs_.pop(m)) {
            break;
        }
        if (!applyMessage(m, changed)) {  // menunggu thread kontrol mengosongkan antrean pensiun
            held_ = m;
            haveHeld_ = true;
            break;
        }
        haveHeld_ = false;
    }
    adoptParked();
    if (changed) publishGraphInfo();
}

void EngineCore::renderBlock(float* outL, float* outR, int frames) {
    if (frames <= 0) return;
    const auto t0 = std::chrono::steady_clock::now();
    int done = 0;
    while (done < frames) {
        const int n = std::min(frames - done, kMaxBlock);
        processChunk(outL + done, outR + done, n);
        done += n;
    }
    const auto ns = std::chrono::duration_cast<std::chrono::nanoseconds>(std::chrono::steady_clock::now() - t0).count();
    callbacks_.fetch_add(1, std::memory_order_relaxed);
    totalNanos_.fetch_add(ns, std::memory_order_relaxed);
    const float us = static_cast<float>(ns) / 1000.0f;
    if (us > maxMicros_.load(std::memory_order_relaxed)) maxMicros_.store(us, std::memory_order_relaxed);
}

void EngineCore::processChunk(float* outL, float* outR, int n) {
    drainMessages();

    if (!playing_.load(std::memory_order_relaxed)) {
        std::fill(outL, outL + n, 0.0f);
        std::fill(outR, outR + n, 0.0f);
        rmsL_.store(0.0f, std::memory_order_relaxed);
        rmsR_.store(0.0f, std::memory_order_relaxed);
        return;
    }

    // Sumber: frame yang kurang diisi senyap. Setelah eof, senyap dihitung sebagai pengurasan ekor;
    // sebelum eof, kekurangan adalah underrun.
    int got = 0;
    if (source_ != nullptr) {
        got = std::min(std::max(source_->read(srcL_.data(), srcR_.data(), n), 0), n);
    }
    if (got < n) {
        std::fill(srcL_.begin() + got, srcL_.begin() + n, 0.0f);
        std::fill(srcR_.begin() + got, srcR_.begin() + n, 0.0f);
        if (source_ != nullptr) {
            if (source_->eof()) {
                sourceEnded_ = true;
                drained_ += n - got;
            } else {
                underrun_.fetch_add(n - got, std::memory_order_relaxed);
            }
        }
    }

    // Jalur kering: tulis sumber ke ring, lalu (hanya bila bypass dipakai) ambil salinan yang ditunda sebesar
    // latensi graf aktif. Ring tidak dibersihkan saat seek atau ganti sumber karena node graf juga tidak di-reset,
    // jadi isi lama di kedua jalur tetap selaras.
    constexpr int64_t kDryMask = kDryCapacity - 1;
    for (int i = 0; i < n; ++i) {
        const size_t w = static_cast<size_t>((dryPos_ + i) & kDryMask);
        dryL_[w] = srcL_[static_cast<size_t>(i)];
        dryR_[w] = srcR_[static_cast<size_t>(i)];
    }
    const float* dryOutL = srcL_.data();
    const float* dryOutR = srcR_.data();
    if (globalBypass_.isRamping() || globalBypass_.target() == 1.0f) {
        const int delay = std::min(std::max(latency_.load(std::memory_order_relaxed), 0), kDryCapacity - kMaxBlock);
        if (delay > 0) {
            for (int i = 0; i < n; ++i) {
                const size_t rd = static_cast<size_t>((dryPos_ + i - delay) & kDryMask);
                dlyL_[static_cast<size_t>(i)] = dryL_[rd];
                dlyR_[static_cast<size_t>(i)] = dryR_[rd];
            }
            dryOutL = dlyL_.data();
            dryOutR = dlyR_.data();
        }
    }
    dryPos_ += n;

    // Graf aktif (atau senyap bila belum ada) dan crossfade ke graf masuk.
    if (active_ != nullptr) {
        active_->process(srcL_.data(), srcR_.data(), outL, outR, n);
    } else {
        std::fill(outL, outL + n, 0.0f);
        std::fill(outR, outR + n, 0.0f);
    }
    if (incoming_ != nullptr) {
        incoming_->process(srcL_.data(), srcR_.data(), bL_.data(), bR_.data(), n);
        for (int i = 0; i < n; ++i) {
            const int f = std::min(fadePos_ + i + 1, kCrossfadeFrames);
            const float w = static_cast<float>(f) / static_cast<float>(kCrossfadeFrames);
            outL[i] = (1.0f - w) * outL[i] + w * bL_[static_cast<size_t>(i)];
            outR[i] = (1.0f - w) * outR[i] + w * bR_[static_cast<size_t>(i)];
        }
        fadePos_ += n;
        if (fadePos_ >= kCrossfadeFrames) {
            if (active_ == nullptr || graphRetire_.canPush()) {
                if (active_ != nullptr) graphRetire_.push(active_);
                active_ = incoming_;
                incoming_ = nullptr;
                fadePos_ = 0;
                publishGraphInfo();
            } else {
                fadePos_ = kCrossfadeFrames;  // bobot tetap 1; selesai setelah thread kontrol membersihkan pensiun
            }
        }
    }

    // Bypass global: crossfade antara keluaran graf dan sumber mentah.
    if (globalBypass_.isRamping()) {
        for (int i = 0; i < n; ++i) {
            const float b = globalBypass_.next();
            outL[i] = (1.0f - b) * outL[i] + b * dryOutL[i];
            outR[i] = (1.0f - b) * outR[i] + b * dryOutR[i];
        }
    } else if (globalBypass_.target() == 1.0f) {
        std::memcpy(outL, dryOutL, static_cast<size_t>(n) * sizeof(float));
        std::memcpy(outR, dryOutR, static_cast<size_t>(n) * sizeof(float));
    }

    // Meter.
    float pl = 0.0f, pr = 0.0f;
    double sl = 0.0, sr = 0.0;
    for (int i = 0; i < n; ++i) {
        pl = std::max(pl, std::fabs(outL[i]));
        pr = std::max(pr, std::fabs(outR[i]));
        sl += static_cast<double>(outL[i]) * outL[i];
        sr += static_cast<double>(outR[i]) * outR[i];
    }
    if (pl > peakL_.load(std::memory_order_relaxed)) peakL_.store(pl, std::memory_order_relaxed);
    if (pr > peakR_.load(std::memory_order_relaxed)) peakR_.store(pr, std::memory_order_relaxed);
    rmsL_.store(static_cast<float>(std::sqrt(sl / n)), std::memory_order_relaxed);
    rmsR_.store(static_cast<float>(std::sqrt(sr / n)), std::memory_order_relaxed);

    // Capture.
    if (captureCap_ > 0) {
        const int w = captureWritten_.load(std::memory_order_relaxed);
        const int k = std::min(n, captureCap_ - w);
        for (int i = 0; i < k; ++i) {
            capture_[static_cast<size_t>(w + i) * 2] = outL[i];
            capture_[static_cast<size_t>(w + i) * 2 + 1] = outR[i];
        }
        if (k > 0) captureWritten_.store(w + k, std::memory_order_release);
    }

    position_.store(source_ != nullptr ? source_->position() : 0, std::memory_order_relaxed);
    if (sourceEnded_ && drained_ >= static_cast<int64_t>(latency_.load(std::memory_order_relaxed)) +
                                        tail_.load(std::memory_order_relaxed)) {
        finished_.store(true, std::memory_order_relaxed);
    }
}

}  // namespace engine
