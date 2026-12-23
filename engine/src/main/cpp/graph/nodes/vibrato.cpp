// Node Vibrato: garis tunda yang panjangnya berayun, sehingga nada naik turun sebesar depthCents.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/frac_delay.h"
#include "../../dsp/lfo.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& vibratoInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 2;
        i.defaults = {5.0f, 20.0f};  // rateHz, depthCents
        i.mins = {0.1f, 0.0f};
        i.maxs = {12.0f, 100.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

// Ayunan dibatasi 20 ms: pada laju yang sangat lambat kedalaman nada ikut berkurang.
constexpr float kMaxSwing = 0.02f * static_cast<float>(kSampleRate);
constexpr int kMaxFrames = 2 * static_cast<int>(kMaxSwing) + 8;

class VibratoNode : public Node {
public:
    VibratoNode() {
        const NodeInfo& i = vibratoInfo();
        for (int k = 0; k < 2; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return 2; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 1) return;
        const NodeInfo& i = vibratoInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) rate_.setTarget(v);
        if (index == 1) depth_.setTarget(v);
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
            const float cents = depth_.next();
            // Kemiringan tunda = simpangan rasio nada, jadi ayunan = (rasio - 1) * fs / (2 pi laju).
            const float ratio = std::exp(cents * (0.69314718f / 1200.0f)) - 1.0f;
            const float swing = std::min(ratio * static_cast<float>(kSampleRate) / (6.2831853f * rate), kMaxSwing);
            lineL_.write(in[0].l[i]);
            lineR_.write(in[0].r[i]);
            const float delay = 2.0f + swing * (1.0f + fastSin(static_cast<float>(phase_)));
            phase_ += static_cast<double>(rate) / kSampleRate;
            if (phase_ >= 1.0) phase_ -= 1.0;
            out.l[i] = lineL_.readCubic(delay);
            out.r[i] = lineR_.readCubic(delay);
        }
    }

private:
    void resetParams() {
        rate_.reset(rate_.target());
        depth_.reset(depth_.target());
    }

    SmoothedValue rate_, depth_;
    FracDelay lineL_, lineR_;
    double phase_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makeVibrato() { return std::make_unique<VibratoNode>(); }

}  // namespace engine
