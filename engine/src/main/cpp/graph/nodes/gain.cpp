#include <cmath>

#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& gainInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 1;
        i.defaults = {0.0f};   // gainDb
        i.mins = {-60.0f};
        i.maxs = {24.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

float dbToLinear(float db) { return std::pow(10.0f, db * 0.05f); }

class GainNode : public Node {
public:
    GainNode() { gain_.reset(1.0f); }

    int paramCount() const override { return 1; }

    void setParam(int index, float value) override {
        if (index != 0) return;
        const NodeInfo& i = gainInfo();
        gain_.setTarget(dbToLinear(sanitizeParam(value, i.mins[0], i.maxs[0], i.defaults[0])));
    }

    void prepare() override {}
    void reset() override { gain_.reset(gain_.target()); }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float g = gain_.next();
            const float l = in[0].l[i] * g;
            const float r = in[0].r[i] * g;
            out.l[i] = l;
            out.r[i] = r;
        }
    }

private:
    SmoothedValue gain_;
};

}  // namespace

std::unique_ptr<Node> makeGain() { return std::make_unique<GainNode>(); }

}  // namespace engine
