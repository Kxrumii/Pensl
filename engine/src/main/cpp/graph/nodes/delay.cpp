#include <algorithm>
#include <cmath>
#include <vector>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& delayInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 3;
        i.defaults = {300.0f, 0.35f, 0.3f};  // timeMs, feedback, mix
        i.mins = {1.0f, 0.0f, 0.0f};
        i.maxs = {2000.0f, 0.95f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr int kMaxDelayFrames = 2000 * kSampleRate / 1000;  // 2000 ms
constexpr int kBufferSize = kMaxDelayFrames + 8;
constexpr int kMaxTailFrames = 10 * kSampleRate;
constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;

class DelayNode : public Node {
public:
    DelayNode() {
        const NodeInfo& i = delayInfo();
        time_.reset(i.defaults[0] * kFramesPerMs);
        feedback_.reset(i.defaults[1]);
        mix_.reset(i.defaults[2]);
    }

    int paramCount() const override { return 3; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 2) return;
        const NodeInfo& i = delayInfo();
        const float v = sanitizeParam(value, i.mins[index], i.maxs[index], i.defaults[index]);
        if (index == 0) time_.setTarget(v * kFramesPerMs);
        if (index == 1) feedback_.setTarget(v);
        if (index == 2) mix_.setTarget(v);
    }

    void prepare() override {
        bufL_.assign(kBufferSize, 0.0f);
        bufR_.assign(kBufferSize, 0.0f);
        write_ = 0;
    }

    void reset() override {
        std::fill(bufL_.begin(), bufL_.end(), 0.0f);
        std::fill(bufR_.begin(), bufR_.end(), 0.0f);
        write_ = 0;
        time_.reset(time_.target());
        feedback_.reset(feedback_.target());
        mix_.reset(mix_.target());
    }

    int tailFrames() const override {
        const int delayFrames = static_cast<int>(std::lround(time_.target()));
        const double fb = feedback_.target();
        if (fb <= 0.0) return std::min(delayFrames, kMaxTailFrames);
        // Ulangan sampai ekor turun di bawah -90 dB (10^-4.5), ditambah satu putaran.
        const double repeats = std::ceil(std::log(std::pow(10.0, -4.5)) / std::log(fb)) + 1.0;
        const double total = repeats * delayFrames;
        return static_cast<int>(std::min(total, static_cast<double>(kMaxTailFrames)));
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float d = time_.next();
            const float fb = feedback_.next();
            const float mix = mix_.next();

            float rp = static_cast<float>(write_) - d;
            if (rp < 0.0f) rp += static_cast<float>(kBufferSize);
            const int i0 = static_cast<int>(rp);
            const float frac = rp - static_cast<float>(i0);
            const int a = i0 % kBufferSize;
            const int b = (a + 1) % kBufferSize;
            const float wetL = bufL_[a] * (1.0f - frac) + bufL_[b] * frac;
            const float wetR = bufR_[a] * (1.0f - frac) + bufR_[b] * frac;

            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            bufL_[write_] = dryL + fb * wetL;
            bufR_[write_] = dryR + fb * wetR;
            write_ = (write_ + 1) % kBufferSize;

            out.l[i] = dryL * (1.0f - mix) + wetL * mix;
            out.r[i] = dryR * (1.0f - mix) + wetR * mix;
        }
    }

private:
    std::vector<float> bufL_, bufR_;
    int write_ = 0;
    SmoothedValue time_, feedback_, mix_;
};

}  // namespace

std::unique_ptr<Node> makeDelay() { return std::make_unique<DelayNode>(); }

}  // namespace engine
