// Node Tremolo: modulasi volume, sinus sampai persegi halus, dengan beda fase antar kanal.
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/lfo.h"
#include "../../dsp/shaper.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& tremoloInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 4;
        i.defaults = {4.0f, 0.5f, 0.0f, 0.0f};  // rateHz, depth, shape, stereoPhase
        i.mins = {0.1f, 0.0f, 0.0f, 0.0f};
        i.maxs = {20.0f, 1.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class TremoloNode : public Node {
public:
    TremoloNode() {
        const NodeInfo& i = tremoloInfo();
        for (int k = 0; k < 4; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        reset();
    }

    int paramCount() const override { return 4; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 3) return;
        const NodeInfo& i = tremoloInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) rate_.setTarget(v);
        if (index == 1) depth_.setTarget(v);
        if (index == 2) shape_.setTarget(v);
        if (index == 3) offset_.setTarget(0.5f * v);
    }

    void prepare() override {}

    void reset() override {
        rate_.reset(rate_.target());
        depth_.reset(depth_.target());
        shape_.reset(shape_.target());
        offset_.reset(offset_.target());
        phase_ = 0.0;
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float rate = rate_.next();
            const float depth = depth_.next();
            const float shape = shape_.next();
            const float offset = offset_.next();
            const float p = static_cast<float>(phase_);
            float pr = p + offset;
            if (pr >= 1.0f) pr -= 1.0f;
            const float gl = 1.0f - depth * (0.5f - 0.5f * wave(p, shape));
            const float gr = 1.0f - depth * (0.5f - 0.5f * wave(pr, shape));
            phase_ += static_cast<double>(rate) / kSampleRate;
            if (phase_ >= 1.0) phase_ -= 1.0;
            out.l[i] = in[0].l[i] * gl;
            out.r[i] = in[0].r[i] * gr;
        }
    }

private:
    static float wave(float phase, float shape) {
        const float s = fastSin(phase);
        return s + shape * (fastTanh(4.0f * s) / fastTanh(3.0f) - s);
    }

    SmoothedValue rate_, depth_, shape_, offset_;
    double phase_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makeTremolo() { return std::make_unique<TremoloNode>(); }

}  // namespace engine
