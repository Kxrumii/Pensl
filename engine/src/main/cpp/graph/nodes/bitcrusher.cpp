// Node Bitcrusher: kedalaman bit dan laju sampel diturunkan untuk warna digital kasar.
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& bitcrusherInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 3;
        i.defaults = {8.0f, 12000.0f, 1.0f};  // bits, rateHz, mix
        i.mins = {2.0f, 500.0f, 0.0f};
        i.maxs = {16.0f, 48000.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class BitcrusherNode : public Node {
public:
    BitcrusherNode() {
        const NodeInfo& i = bitcrusherInfo();
        for (int k = 0; k < 3; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        reset();
    }

    int paramCount() const override { return 3; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 2) return;
        const NodeInfo& i = bitcrusherInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) bits_.setTarget(v);
        if (index == 1) rate_.setTarget(v);
        if (index == 2) mix_.setTarget(v);
    }

    void prepare() override {}

    void reset() override {
        bits_.reset(bits_.target());
        rate_.reset(rate_.target());
        mix_.reset(mix_.target());
        phase_ = 1.0;  // sampel pertama langsung diambil
        heldL_ = heldR_ = 0.0f;
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float bits = bits_.next();
            const float rate = rate_.next();
            const float mix = mix_.next();
            if (bits != lastBits_) {
                lastBits_ = bits;
                steps_ = std::pow(2.0f, bits - 1.0f);
            }
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            if (phase_ >= 1.0) {
                phase_ -= 1.0;
                heldL_ = std::round(dryL * steps_) / steps_;
                heldR_ = std::round(dryR * steps_) / steps_;
            }
            phase_ += static_cast<double>(rate) / kSampleRate;
            out.l[i] = dryL * (1.0f - mix) + heldL_ * mix;
            out.r[i] = dryR * (1.0f - mix) + heldR_ * mix;
        }
    }

private:
    SmoothedValue bits_, rate_, mix_;
    double phase_ = 1.0;
    float heldL_ = 0.0f, heldR_ = 0.0f;
    float lastBits_ = -1.0f, steps_ = 128.0f;
};

}  // namespace

std::unique_ptr<Node> makeBitcrusher() { return std::make_unique<BitcrusherNode>(); }

}  // namespace engine
