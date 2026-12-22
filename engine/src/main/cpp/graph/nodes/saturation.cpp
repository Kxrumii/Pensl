// Node Saturation: drive ke soft clipper, peredam nada (one-pole), lalu mix dan level keluaran.
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/shaper.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& saturationInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 4;
        i.defaults = {6.0f, 12000.0f, 0.0f, 1.0f};  // driveDb, toneHz, outputDb, mix
        i.mins = {0.0f, 1000.0f, -24.0f, 0.0f};
        i.maxs = {36.0f, 20000.0f, 12.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class SaturationNode : public Node {
public:
    SaturationNode() {
        const NodeInfo& i = saturationInfo();
        for (int k = 0; k < 4; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        reset();
    }

    int paramCount() const override { return 4; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 3) return;
        const NodeInfo& i = saturationInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) drive_.setTarget(std::pow(10.0f, v / 20.0f));
        if (index == 1) tone_.setTarget(1.0f - std::exp(-6.2831853f * v / static_cast<float>(kSampleRate)));
        if (index == 2) output_.setTarget(std::pow(10.0f, v / 20.0f));
        if (index == 3) mix_.setTarget(v);
    }

    void prepare() override {}

    void reset() override {
        drive_.reset(drive_.target());
        tone_.reset(tone_.target());
        output_.reset(output_.target());
        mix_.reset(mix_.target());
        lpL_ = lpR_ = 0.0f;
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float drive = drive_.next();
            const float a = tone_.next();
            const float gain = output_.next();
            const float mix = mix_.next();
            // Kompensasi level: akar drive, supaya kenop drive tidak sekadar menaikkan volume.
            const float makeup = 1.0f / std::sqrt(drive);
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            lpL_ += a * (fastTanh(drive * dryL) * makeup - lpL_);
            lpR_ += a * (fastTanh(drive * dryR) * makeup - lpR_);
            if (std::fabs(lpL_) < 1e-20f) lpL_ = 0.0f;
            if (std::fabs(lpR_) < 1e-20f) lpR_ = 0.0f;
            out.l[i] = (dryL * (1.0f - mix) + lpL_ * mix) * gain;
            out.r[i] = (dryR * (1.0f - mix) + lpR_ * mix) * gain;
        }
    }

private:
    SmoothedValue drive_, tone_, output_, mix_;
    float lpL_ = 0.0f, lpR_ = 0.0f;
};

}  // namespace

std::unique_ptr<Node> makeSaturation() { return std::make_unique<SaturationNode>(); }

}  // namespace engine
