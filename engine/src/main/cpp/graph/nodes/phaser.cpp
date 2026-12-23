// Node Phaser: rantai all-pass orde satu yang disapu LFO. Selalu dua belas tingkat yang dihitung dan keluarannya
// diambil pada tingkat yang dipilih, sehingga jumlah tingkat bisa diganti lewat crossfade tanpa klik.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/lfo.h"
#include "../../dsp/soft_limit.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& phaserInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 6;
        i.defaults = {0.5f, 0.7f, 0.4f, 6.0f, 0.5f, 0.5f};  // rateHz, depth, feedback, stages, mix, stereoPhase
        i.mins = {0.05f, 0.0f, 0.0f, 2.0f, 0.0f, 0.0f};
        i.maxs = {8.0f, 1.0f, 0.9f, 12.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr int kStages = 12;
constexpr float kLowHz = 150.0f;
constexpr float kRange = 20.0f;  // 150 sampai 3000 Hz
constexpr float kFadeStep = 1.0f / (0.03f * static_cast<float>(kSampleRate));

struct Chain {
    float z[kStages] = {};
    float last = 0.0f;  // keluaran sebelumnya untuk umpan balik

    // Keluaran pada tingkat `from`, dilebur ke tingkat `to` sebanyak `fade`.
    float process(float x, float a, float feedback, int from, int to, float fade) {
        float v = x + feedback * last;
        float atFrom = v, atTo = v;
        for (int k = 0; k < kStages; ++k) {
            const float y = a * v + z[k];
            z[k] = v - a * y;
            if (std::fabs(z[k]) < 1e-20f) z[k] = 0.0f;
            v = y;
            if (k + 1 == from) atFrom = v;
            if (k + 1 == to) atTo = v;
        }
        last = atFrom + fade * (atTo - atFrom);
        return last;
    }
};

class PhaserNode : public Node {
public:
    PhaserNode() {
        const NodeInfo& i = phaserInfo();
        for (int k = 0; k < 6; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return 6; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 5) return;
        const NodeInfo& i = phaserInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) rate_.setTarget(v);
        if (index == 1) depth_.setTarget(v);
        if (index == 2) feedback_.setTarget(v);
        if (index == 3) wanted_ = 2 * static_cast<int>(std::lround(0.5f * v));
        if (index == 4) mix_.setTarget(v);
        if (index == 5) offset_.setTarget(0.5f * v);
    }

    void prepare() override {}

    void reset() override {
        resetParams();
        left_ = Chain{};
        right_ = Chain{};
        phase_ = 0.0;
    }

    // Umpan balik penuh pada frekuensi sapuan terendah.
    int tailFrames() const override { return 3 * kSampleRate; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float rate = rate_.next();
            const float depth = depth_.next();
            const float feedback = feedback_.next();
            const float mix = mix_.next();
            const float offset = offset_.next();
            if (next_ == stages_ && wanted_ != stages_) {
                next_ = wanted_;
                fade_ = 0.0f;
            }
            if (next_ != stages_) fade_ = std::min(1.0f, fade_ + kFadeStep);
            const float p = static_cast<float>(phase_);
            float pr = p + offset;
            if (pr >= 1.0f) pr -= 1.0f;
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            const float wetL = left_.process(dryL, coefficient(p, depth), feedback, stages_, next_, fade_);
            const float wetR = right_.process(dryR, coefficient(pr, depth), feedback, stages_, next_, fade_);
            if (next_ != stages_ && fade_ >= 1.0f) {
                stages_ = next_;
                fade_ = 0.0f;
            }
            phase_ += static_cast<double>(rate) / kSampleRate;
            if (phase_ >= 1.0) phase_ -= 1.0;
            // Resonansi pada umpan balik tinggi bisa jauh di atas masukan, jadi wet dibatasi lunak di atas 1,0.
            out.l[i] = dryL * (1.0f - mix) + softLimit(wetL) * mix;
            out.r[i] = dryR * (1.0f - mix) + softLimit(wetR) * mix;
        }
    }

private:
    static float coefficient(float phase, float depth) {
        const float position = 0.5f + 0.5f * depth * fastSin(phase);
        const float hz = kLowHz * std::exp(position * std::log(kRange));
        const float x = 3.14159265f * hz / static_cast<float>(kSampleRate);
        const float t = x + x * x * x / 3.0f;  // tan(x) untuk x kecil (paling besar 0,2)
        return (t - 1.0f) / (t + 1.0f);
    }

    void resetParams() {
        stages_ = next_ = wanted_;
        fade_ = 0.0f;
        rate_.reset(rate_.target());
        depth_.reset(depth_.target());
        feedback_.reset(feedback_.target());
        mix_.reset(mix_.target());
        offset_.reset(offset_.target());
    }

    SmoothedValue rate_, depth_, feedback_, mix_, offset_;
    Chain left_, right_;
    int wanted_ = 6, stages_ = 6, next_ = 6;
    float fade_ = 0.0f;
    double phase_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makePhaser() { return std::make_unique<PhaserNode>(); }

}  // namespace engine
