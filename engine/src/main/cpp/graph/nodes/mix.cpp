#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& mixInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kMaxMixInputs;
        i.defaults = {1.0f, 1.0f, 1.0f, 1.0f};  // gain0..gain3
        i.mins = {0.0f, 0.0f, 0.0f, 0.0f};
        i.maxs = {2.0f, 2.0f, 2.0f, 2.0f};
        i.maxInputs = kMaxMixInputs;
        return i;
    }();
    return info;
}

namespace {

class MixNode : public Node {
public:
    MixNode() {
        for (auto& g : gains_) g.reset(1.0f);
    }

    int paramCount() const override { return kMaxMixInputs; }

    void setParam(int index, float value) override {
        if (index < 0 || index >= kMaxMixInputs) return;
        const NodeInfo& i = mixInfo();
        gains_[index].setTarget(sanitizeParam(value, i.mins[index], i.maxs[index], i.defaults[index]));
    }

    void prepare() override {}
    void reset() override {
        for (auto& g : gains_) g.reset(g.target());
    }

    void process(const StereoIn* in, int inputCount, StereoOut out, int frames) override {
        const int n = inputCount < kMaxMixInputs ? inputCount : kMaxMixInputs;
        for (int i = 0; i < frames; ++i) {
            float accL = 0.0f;
            float accR = 0.0f;
            // Semua penghalus dimajukan tiap sampel, apa pun jumlah masukan yang tersambung.
            for (int k = 0; k < kMaxMixInputs; ++k) {
                const float g = gains_[k].next();
                if (k < n) {
                    accL += g * in[k].l[i];
                    accR += g * in[k].r[i];
                }
            }
            out.l[i] = accL;
            out.r[i] = accR;
        }
    }

private:
    SmoothedValue gains_[kMaxMixInputs];
};

}  // namespace

std::unique_ptr<Node> makeMix() { return std::make_unique<MixNode>(); }

}  // namespace engine
