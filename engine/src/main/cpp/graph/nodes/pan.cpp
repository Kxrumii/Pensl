#include <algorithm>
#include <cmath>

#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& panInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 1;
        i.defaults = {0.0f};   // pan: -1 kiri .. 1 kanan
        i.mins = {-1.0f};
        i.maxs = {1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

// Hukum pan: sisi yang berlawanan diredam mengikuti kosinus, sisi searah tetap penuh.
float sideGain(double amount) {
    const double pi = 3.14159265358979323846;
    return static_cast<float>(std::max(0.0, std::cos(amount * pi / 2.0)));
}

class PanNode : public Node {
public:
    PanNode() {
        l_.reset(1.0f);
        r_.reset(1.0f);
    }

    int paramCount() const override { return 1; }

    void setParam(int index, float value) override {
        if (index != 0) return;
        const NodeInfo& i = panInfo();
        const float p = sanitizeParam(value, i.mins[0], i.maxs[0], i.defaults[0]);
        l_.setTarget(sideGain(std::max(0.0f, p)));
        r_.setTarget(sideGain(std::max(0.0f, -p)));
    }

    void prepare() override {}
    void reset() override {
        l_.reset(l_.target());
        r_.reset(r_.target());
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float gl = l_.next();
            const float gr = r_.next();
            const float l = in[0].l[i] * gl;
            const float r = in[0].r[i] * gr;
            out.l[i] = l;
            out.r[i] = r;
        }
    }

private:
    SmoothedValue l_, r_;
};

}  // namespace

std::unique_ptr<Node> makePan() { return std::make_unique<PanNode>(); }

}  // namespace engine
