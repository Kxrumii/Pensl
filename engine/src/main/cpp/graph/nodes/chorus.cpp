// Node Chorus: dua suara bertunda termodulasi per kanal; width menggeser fase LFO kanal kanan.
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/frac_delay.h"
#include "../../dsp/lfo.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& chorusInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 4;
        i.defaults = {0.8f, 4.0f, 0.5f, 1.0f};  // rateHz, depthMs, mix, width
        i.mins = {0.05f, 0.0f, 0.0f, 0.0f};
        i.maxs = {8.0f, 12.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr float kBaseMs = 7.0f;
constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;
constexpr int kMaxFrames = 20 * kSampleRate / 1000;

class ChorusNode : public Node {
public:
    ChorusNode() {
        const NodeInfo& i = chorusInfo();
        for (int k = 0; k < 4; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return 4; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 3) return;
        const NodeInfo& i = chorusInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) rate_.setTarget(v);
        if (index == 1) depth_.setTarget(v * kFramesPerMs);
        if (index == 2) mix_.setTarget(v);
        if (index == 3) offset_.setTarget(0.25f * v);
    }

    void prepare() override {
        lineL_.prepare(kMaxFrames);
        lineR_.prepare(kMaxFrames);
    }

    void reset() override {
        resetParams();
        lineL_.reset();
        lineR_.reset();
        phase_ = 0.0;
    }

    int tailFrames() const override { return kMaxFrames; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float rate = rate_.next();
            const float depth = depth_.next();
            const float mix = mix_.next();
            const float offset = offset_.next();
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            lineL_.write(dryL);
            lineR_.write(dryR);
            const float p = static_cast<float>(phase_);
            const float wetL = 0.5f * (voice(lineL_, p, depth) + voice(lineL_, p + 0.5f, depth));
            const float wetR = 0.5f * (voice(lineR_, p + offset, depth) + voice(lineR_, p + offset + 0.5f, depth));
            phase_ += static_cast<double>(rate) / kSampleRate;
            if (phase_ >= 1.0) phase_ -= 1.0;
            out.l[i] = dryL * (1.0f - mix) + wetL * mix;
            out.r[i] = dryR * (1.0f - mix) + wetR * mix;
        }
    }

private:
    static float voice(const FracDelay& line, float phase, float depthFrames) {
        phase -= std::floor(phase);
        return line.read(kBaseMs * kFramesPerMs + depthFrames * (0.5f + 0.5f * fastSin(phase)));
    }

    void resetParams() {
        rate_.reset(rate_.target());
        depth_.reset(depth_.target());
        mix_.reset(mix_.target());
        offset_.reset(offset_.target());
    }

    SmoothedValue rate_, depth_, mix_, offset_;
    FracDelay lineL_, lineR_;
    double phase_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makeChorus() { return std::make_unique<ChorusNode>(); }

}  // namespace engine
