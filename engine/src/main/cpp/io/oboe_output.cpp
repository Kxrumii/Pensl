#include "io/oboe_output.h"

#include <oboe/Oboe.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <mutex>
#include <optional>
#include <thread>
#include <vector>

#include "core/constants.h"
#include "core/denormal.h"
#include "engine/engine_core.h"

namespace engine {

namespace {
constexpr int kScratchFrames = 2048;  // potongan render per iterasi di callback
constexpr auto kPollInterval = std::chrono::milliseconds(250);
}  // namespace

struct OboeOutput::Impl : public oboe::AudioStreamDataCallback,
                          public oboe::AudioStreamErrorCallback,
                          public std::enable_shared_from_this<OboeOutput::Impl> {
    // ---- Thread audio (callback) ----
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* audioData, int32_t numFrames) override {
        // FTZ untuk thread callback. Stream yang dibuka ulang bisa memakai thread baru atau thread lama; dipasang
        // ulang di callback pertama tiap stream (generasi berbeda). Alokasi TLS hanya terjadi di callback pertama.
        thread_local std::optional<ScopedFlushToZero> ftz;
        thread_local int ftzGeneration = -1;
        const int gen = streamGeneration.load(std::memory_order_acquire);
        if (ftzGeneration != gen) {
            ftz.reset();
            ftz.emplace();
            ftzGeneration = gen;
        }
        auto* out = static_cast<float*>(audioData);
        EngineCore* c = core.load(std::memory_order_acquire);
        int done = 0;
        while (done < numFrames) {
            const int n = std::min(kScratchFrames, numFrames - done);
            if (c != nullptr) {
                c->renderBlock(scratchL, scratchR, n);
            } else {
                std::fill(scratchL, scratchL + n, 0.0f);
                std::fill(scratchR, scratchR + n, 0.0f);
            }
            for (int i = 0; i < n; ++i) {
                out[(done + i) * 2] = scratchL[i];
                out[(done + i) * 2 + 1] = scratchR[i];
            }
            done += n;
        }
        return oboe::DataCallbackResult::Continue;
    }

    // Stream sudah ditutup Oboe (headphone dicabut, perangkat berubah, ...). Dipanggil dari thread Oboe, bukan
    // thread callback; pembukaan ulang sebenarnya dikerjakan thread kontrol.
    void onErrorAfterClose(oboe::AudioStream*, oboe::Result) override { requestReopen(); }

    void requestReopen() {
        if (stopping.load()) return;
        {
            std::lock_guard<std::mutex> lock(mu);
            reopenRequested = true;
        }
        cv.notify_all();
    }

    // ---- Thread kontrol ----
    bool openStream(std::string* error) {
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(oboe::ChannelCount::Stereo)
            ->setSampleRate(kSampleRate)
            ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
            ->setUsage(oboe::Usage::Media)
            ->setDataCallback(shared_from_this())
            ->setErrorCallback(shared_from_this());
        std::shared_ptr<oboe::AudioStream> s;
        oboe::Result res = b.openStream(s);
        if (res != oboe::Result::OK) {
            if (error) *error = std::string("openStream gagal: ") + oboe::convertToText(res);
            return false;
        }
        s->setPerformanceHintEnabled(false);
        const int burst = std::max(1, s->getFramesPerBurst());
        s->setBufferSizeInFrames(burst * bufferMult);  // bufferMult yang sudah menyesuaikan dipertahankan antar-stream
        streamGeneration.fetch_add(1, std::memory_order_release);
        res = s->requestStart();
        if (res != oboe::Result::OK) {
            if (error) *error = std::string("requestStart gagal: ") + oboe::convertToText(res);
            s->close();
            return false;
        }
        {
            std::lock_guard<std::mutex> lock(mu);
            stream = std::move(s);
        }
        lastXruns = injectedXruns.load();  // stream baru mulai dari 0 xrun
        return true;
    }

    // Menutup stream yang ada (bila masih ada) dan menambahkan xrun-nya ke hitungan kumulatif.
    void closeStream() {
        std::shared_ptr<oboe::AudioStream> s;
        {
            std::lock_guard<std::mutex> lock(mu);
            s = std::move(stream);
            if (s) {
                if (auto x = s->getXRunCount()) xrunsBase += x.value();
            }
        }
        if (!s) return;
        s->stop();
        s->close();
    }

    void controlMain() {
        std::unique_lock<std::mutex> lock(mu);
        while (!stopping.load()) {
            cv.wait_for(lock, kPollInterval, [&] { return stopping.load() || reopenRequested; });
            if (stopping.load()) break;
            const bool reopen = reopenRequested || retryReopen;
            reopenRequested = false;
            lock.unlock();
            if (reopen) {
                closeStream();
                if (const int hold = holdReopenMs.exchange(0); hold > 0) {
                    std::unique_lock<std::mutex> hl(mu);
                    cv.wait_for(hl, std::chrono::milliseconds(hold), [&] { return stopping.load(); });
                }
                std::string err;
                if (openStream(&err)) {
                    retryReopen = false;
                    reopens.fetch_add(1);
                } else {
                    retryReopen = true;  // perangkat belum tersedia: coba lagi di putaran polling berikutnya
                }
            } else {
                adaptBuffer();
            }
            lock.lock();
        }
    }

    // Naikkan buffer satu burst bila ada xrun baru, sampai kMaxBurstMultiplier.
    void adaptBuffer() {
        std::shared_ptr<oboe::AudioStream> s;
        {
            std::lock_guard<std::mutex> lock(mu);
            s = stream;
        }
        if (!s) return;
        int xr = injectedXruns.load();
        if (auto x = s->getXRunCount()) xr += x.value();
        if (xr > lastXruns && bufferMult < kMaxBurstMultiplier) {
            ++bufferMult;
            s->setBufferSizeInFrames(std::max(1, s->getFramesPerBurst()) * bufferMult);
        }
        lastXruns = xr;
    }

    // ---- Keadaan ----
    std::atomic<EngineCore*> core{nullptr};
    std::atomic<int> streamGeneration{0};
    std::atomic<bool> stopping{false};
    std::atomic<int> injectedXruns{0};
    std::atomic<int> reopens{0};
    std::atomic<int> holdReopenMs{0};  // kait uji
    float scratchL[kScratchFrames] = {};
    float scratchR[kScratchFrames] = {};

    mutable std::mutex mu;  // melindungi stream, reopenRequested, dan menjadi mutex cv
    std::condition_variable cv;
    std::shared_ptr<oboe::AudioStream> stream;
    bool reopenRequested = false;
    bool retryReopen = false;  // hanya thread kontrol
    std::thread control;
    int bufferMult = 2;  // hanya thread kontrol (dan start() sebelum thread jalan)
    int lastXruns = 0;
    int xrunsBase = 0;  // dilindungi mu
    std::atomic<bool> started{false};
};

OboeOutput::OboeOutput() : impl_(std::make_shared<Impl>()) {}

OboeOutput::~OboeOutput() { stop(); }

bool OboeOutput::start(EngineCore& core, int burstMultiplier, std::string* error) {
    Impl& d = *impl_;
    if (d.started) {
        if (error) *error = "stream sudah berjalan";
        return false;
    }
    d.stopping.store(false);
    d.core.store(&core, std::memory_order_release);
    d.bufferMult = std::min(std::max(burstMultiplier, 1), kMaxBurstMultiplier);
    {
        std::lock_guard<std::mutex> lock(d.mu);
        d.xrunsBase = 0;
    }
    d.retryReopen = false;
    d.injectedXruns.store(0);
    d.reopens.store(0);
    d.reopenRequested = false;
    if (!d.openStream(error)) {
        d.core.store(nullptr, std::memory_order_release);
        return false;
    }
    d.started = true;
    d.control = std::thread([impl = impl_] { impl->controlMain(); });
    return true;
}

void OboeOutput::stop() {
    Impl& d = *impl_;
    if (!d.started) return;
    d.stopping.store(true);
    d.cv.notify_all();
    if (d.control.joinable()) d.control.join();
    d.closeStream();
    d.core.store(nullptr, std::memory_order_release);
    d.started = false;
}

bool OboeOutput::running() const {
    std::lock_guard<std::mutex> lock(impl_->mu);
    return impl_->started && impl_->stream != nullptr;
}

bool OboeOutput::started() const { return impl_->started.load(); }

StreamInfo OboeOutput::info() const {
    const Impl& d = *impl_;
    StreamInfo i;
    std::shared_ptr<oboe::AudioStream> s;
    int base = 0;
    {
        std::lock_guard<std::mutex> lock(d.mu);
        s = d.stream;
        base = d.xrunsBase;
    }
    i.reopenCount = d.reopens.load();
    i.xruns = base + d.injectedXruns.load();
    i.latencyMs = -1.0;
    if (s) {
        i.running = true;
        i.sampleRate = s->getSampleRate();
        i.framesPerBurst = s->getFramesPerBurst();
        i.bufferFrames = s->getBufferSizeInFrames();
        i.api = static_cast<int>(s->getAudioApi());
        i.performanceMode = static_cast<int>(s->getPerformanceMode());
        i.sharingMode = static_cast<int>(s->getSharingMode());
        if (auto x = s->getXRunCount()) i.xruns += x.value();
        if (auto l = s->calculateLatencyMillis()) i.latencyMs = l.value();
    }
    return i;
}

void OboeOutput::debugForceReopen() { impl_->requestReopen(); }

void OboeOutput::debugHoldReopen(int ms) { impl_->holdReopenMs.store(std::max(ms, 0)); }

void OboeOutput::debugInjectXruns(int n) {
    if (n > 0) impl_->injectedXruns.fetch_add(n);
    impl_->cv.notify_all();
}

}  // namespace engine
