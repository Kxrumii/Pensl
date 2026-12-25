#include "offline/offline_renderer.h"

#include <algorithm>
#include <vector>

#include "core/constants.h"
#include "core/denormal.h"

namespace engine {

namespace {

constexpr int kRenderBlock = 1024;
// Node membatasi ekornya pada 20 detik. Ekor sepanjang itu bisa masih terdengar saat dipotong (mis. delay
// dengan umpan balik tinggi), jadi 2 detik terakhirnya dipudarkan.
constexpr int64_t kTailCap = 20 * static_cast<int64_t>(kSampleRate);
constexpr int64_t kFadeFrames = 2 * static_cast<int64_t>(kSampleRate);

// Membatasi sumber ke [posisi sekarang, end). Posisi, seek, dan loop diteruskan ke sumber asli.
class RangeSource : public AudioSource {
public:
    RangeSource(std::unique_ptr<AudioSource> in, int64_t end) : in_(std::move(in)), end_(end) {}
    int64_t totalFrames() const override { return end_; }
    int read(float* l, float* r, int frames) override {
        const int64_t left = end_ - in_->position();
        if (left <= 0) return 0;
        return in_->read(l, r, static_cast<int>(std::min<int64_t>(frames, left)));
    }
    void seek(int64_t frame) override { in_->seek(std::min(frame, end_)); }
    void setLoop(int64_t start, int64_t end) override { in_->setLoop(start, std::min(end, end_)); }
    void clearLoop() override { in_->clearLoop(); }
    bool eof() const override { return in_->position() >= end_ || in_->eof(); }
    int64_t position() const override { return in_->position(); }
    void setBlocking(bool b) override { in_->setBlocking(b); }

private:
    std::unique_ptr<AudioSource> in_;
    int64_t end_;
};

}  // namespace

RenderResult renderOffline(const GraphDesc& graph, std::unique_ptr<AudioSource> source, FrameSink& sink,
                           const RenderOptions& options, std::atomic<bool>* cancel, std::atomic<float>* progress) {
    RenderResult res;
    auto finishWith = [&](RenderResult::Status s, const char* msg) {
        sink.abort();
        res.status = s;
        res.message = msg;
        return res;
    };
    if (progress) progress->store(0.0f, std::memory_order_relaxed);
    if (!source) return finishWith(RenderResult::Status::BadInput, "sumber audio kosong");

    const int64_t total = source->totalFrames();
    const int64_t start = options.startFrame;
    const int64_t end = options.endFrame < 0 ? total : std::min(options.endFrame, total);
    if (start < 0 || start > end) return finishWith(RenderResult::Status::BadInput, "rentang render tidak valid");

    // FTZ untuk thread render ini; harus sama dengan thread audio real-time supaya hasilnya identik bit.
    ScopedFlushToZero ftz;
    EngineCore engine;
    engine.setFirstGraphImmediate(true);
    GraphError err = GraphError::Ok;
    if (!engine.setGraph(graph, &err)) return finishWith(RenderResult::Status::BadInput, "graf tidak valid");

    const int64_t latency = engine.graphLatencyFrames();
    const int64_t target = (end - start) + engine.graphTailFrames();

    const int64_t fade = engine.graphTailFrames() >= kTailCap ? kFadeFrames : 0;

    source->setBlocking(true);
    source->seek(start);
    engine.setSource(std::make_unique<RangeSource>(std::move(source), end));
    engine.play();

    std::vector<float> l(kRenderBlock), r(kRenderBlock);
    int64_t skip = latency;
    int64_t written = 0;
    while (written < target) {
        if (cancel && cancel->load(std::memory_order_relaxed)) {
            res.framesWritten = written;
            return finishWith(RenderResult::Status::Cancelled, "dibatalkan");
        }
        engine.renderBlock(l.data(), r.data(), kRenderBlock);
        int offset = 0;
        if (skip > 0) {
            offset = static_cast<int>(std::min<int64_t>(skip, kRenderBlock));
            skip -= offset;
        }
        const int take = static_cast<int>(std::min<int64_t>(kRenderBlock - offset, target - written));
        if (take > 0) {
            for (int i = 0; fade > 0 && i < take; ++i) {
                const int64_t left = target - 1 - (written + i);
                if (left >= fade) continue;
                const float gain = static_cast<float>(left) / static_cast<float>(fade);
                l[static_cast<size_t>(offset + i)] *= gain;
                r[static_cast<size_t>(offset + i)] *= gain;
            }
            if (!sink.write(l.data() + offset, r.data() + offset, take)) {
                res.framesWritten = written;
                return finishWith(RenderResult::Status::IoError, "menulis keluaran gagal");
            }
            written += take;
            if (progress) progress->store(static_cast<float>(written) / static_cast<float>(target), std::memory_order_relaxed);
        }
    }
    res.framesWritten = written;
    if (!sink.finish()) return finishWith(RenderResult::Status::IoError, "menyelesaikan keluaran gagal");
    if (progress) progress->store(1.0f, std::memory_order_relaxed);
    return res;
}

}  // namespace engine
