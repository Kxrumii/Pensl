// Node Flanger: satu salinan bertunda sangat pendek yang disapu LFO, dengan umpan balik positif atau negatif.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/frac_delay.h"
#include "../../dsp/lfo.h"
#include "../../dsp/soft_limit.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& flangerInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 6;
        i.defaults = {0.25f, 2.0f, 1.0f, 0.5f, 0.5f, 0.5f};  // rateHz, depthMs, delayMs, feedback, mix, stereoPhase
        i.mins = {0.05f, 0.0f, 0.2f, -0.9f, 0.0f, 0.0f};
        i.maxs = {8.0f, 8.0f, 10.0f, 0.9f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;
constexpr int kMaxFrames = 20 * kSampleRate / 1000;
// Perubahan waktu tunda paling cepat 0,05 sampel per sampel, supaya nada tidak melonjak saat kenop digeser.
constexpr float kSlew = 0.05f;

class FlangerNode : public Node {
public:
    FlangerNode() {
        const NodeInfo& i = flangerInfo();
        for (int k = 0; k < 6; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return 6; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 5) return;
        const NodeInfo& i = flangerInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) rate_.setTarget(v);
        if (index == 1) depthTarget_ = v * kFramesPerMs;
        if (index == 2) delayTarget_ = v * kFramesPerMs;
        if (index == 3) feedback_.setTarget(v);
        if (index == 4) mix_.setTarget(v);
        if (index == 5) offset_.setTarget(0.5f * v);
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

    // Waktu sampai umpan balik turun ke 1e-4.
    int tailFrames() const override {
        const float f = std::min(std::max(std::fabs(feedback_.target()), 0.01f), 0.9f);
        return kMaxFrames * (1 + static_cast<int>(std::ceil(std::log(1e-4f) / std::log(f))));
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float rate = rate_.next();
            depth_ += std::min(std::max(depthTarget_ - depth_, -kSlew), kSlew);
            delay_ += std::min(std::max(delayTarget_ - delay_, -kSlew), kSlew);
            const float depth = depth_;
            const float delay = delay_;
            const float feedback = feedback_.next();
            const float mix = mix_.next();
            const float offset = offset_.next();
            const float p = static_cast<float>(phase_);
            float pr = p + offset;
            if (pr >= 1.0f) pr -= 1.0f;
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            // Dibaca sebelum menulis, jadi "sampel terakhir" berjarak satu dari sampel sekarang.
            const float wetL = lineL_.read(delay + depth * (0.5f + 0.5f * fastSin(p)) - 1.0f);
            const float wetR = lineR_.read(delay + depth * (0.5f + 0.5f * fastSin(pr)) - 1.0f);
            lineL_.write(flush(dryL + feedback * wetL));
            lineR_.write(flush(dryR + feedback * wetR));
            phase_ += static_cast<double>(rate) / kSampleRate;
            if (phase_ >= 1.0) phase_ -= 1.0;
            // Resonansi pada umpan balik tinggi bisa jauh di atas masukan, jadi wet dibatasi lunak di atas 1,0.
            out.l[i] = dryL * (1.0f - mix) + softLimit(wetL) * mix;
            out.r[i] = dryR * (1.0f - mix) + softLimit(wetR) * mix;
        }
    }

private:
    static float flush(float x) { return std::fabs(x) < 1e-20f ? 0.0f : x; }

    void resetParams() {
        rate_.reset(rate_.target());
        depth_ = depthTarget_;
        delay_ = delayTarget_;
        feedback_.reset(feedback_.target());
        mix_.reset(mix_.target());
        offset_.reset(offset_.target());
    }

    SmoothedValue rate_, feedback_, mix_, offset_;
    float depthTarget_ = 0.0f, delayTarget_ = 0.0f, depth_ = 0.0f, delay_ = 0.0f;
    FracDelay lineL_, lineR_;
    double phase_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makeFlanger() { return std::make_unique<FlangerNode>(); }

}  // namespace engine
