// Node Chorus: dua sampai lima suara bertunda termodulasi per kanal dengan fase LFO disebar rata;
// width menggeser fase LFO kanal kanan. Jumlah suara berganti lewat crossfade supaya tidak berbunyi klik.
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/frac_delay.h"
#include "../../dsp/lfo.h"
#include "../../dsp/wet_band.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& chorusInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 7;
        i.defaults = {0.8f, 4.0f, 0.5f, 1.0f, 2.0f, 20.0f, 20000.0f};  // rateHz, depthMs, mix, width, voices, lowCutHz, highCutHz
        i.mins = {0.05f, 0.0f, 0.0f, 0.0f, 2.0f, 20.0f, 500.0f};
        i.maxs = {8.0f, 12.0f, 1.0f, 1.0f, 5.0f, 2000.0f, 20000.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr float kBaseMs = 7.0f;
constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;
constexpr int kMaxFrames = 20 * kSampleRate / 1000;
constexpr float kFadeStep = 1.0f / (0.03f * static_cast<float>(kSampleRate));

class ChorusNode : public Node {
public:
    ChorusNode() {
        const NodeInfo& i = chorusInfo();
        for (int k = 0; k < 7; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return 7; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 6) return;
        const NodeInfo& i = chorusInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) rate_.setTarget(v);
        if (index == 1) depth_.setTarget(v * kFramesPerMs);
        if (index == 2) mix_.setTarget(v);
        if (index == 3) offset_.setTarget(0.25f * v);
        if (index == 4) wanted_ = static_cast<int>(std::lround(v));
        if (index == 5) lowCut_.setTarget(v);
        if (index == 6) highCut_.setTarget(v);
    }

    void prepare() override {
        lineL_.prepare(kMaxFrames);
        lineR_.prepare(kMaxFrames);
    }

    void reset() override {
        resetParams();
        lineL_.reset();
        lineR_.reset();
        band_.reset();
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
            const float lowCut = lowCut_.next();
            const float highCut = highCut_.next();
            const float p = static_cast<float>(phase_);
            if (next_ == voices_ && wanted_ != voices_) {
                next_ = wanted_;
                fade_ = 0.0f;
            }
            float wetL = mixVoices(lineL_, p, depth, voices_);
            float wetR = mixVoices(lineR_, p + offset, depth, voices_);
            if (next_ != voices_) {
                fade_ = std::min(1.0f, fade_ + kFadeStep);
                wetL += fade_ * (mixVoices(lineL_, p, depth, next_) - wetL);
                wetR += fade_ * (mixVoices(lineR_, p + offset, depth, next_) - wetR);
                if (fade_ >= 1.0f) voices_ = next_;
            }
            band_.process(wetL, wetR, lowCut, highCut);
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

    // Bobot 1/sqrt(2n) menjaga daya sama dengan dua suara (bobot 0,5).
    static float mixVoices(const FracDelay& line, float phase, float depthFrames, int voices) {
        static constexpr float kGain[6] = {0.0f, 0.0f, 0.5f, 0.40824829f, 0.35355339f, 0.31622777f};
        float sum = 0.0f;
        for (int k = 0; k < voices; ++k)
            sum += voice(line, phase + static_cast<float>(k) / static_cast<float>(voices), depthFrames);
        return kGain[voices] * sum;
    }

    void resetParams() {
        voices_ = next_ = wanted_;
        fade_ = 0.0f;
        lowCut_.reset(lowCut_.target());
        highCut_.reset(highCut_.target());
        rate_.reset(rate_.target());
        depth_.reset(depth_.target());
        mix_.reset(mix_.target());
        offset_.reset(offset_.target());
    }

    SmoothedValue rate_, depth_, mix_, offset_, lowCut_, highCut_;
    FracDelay lineL_, lineR_;
    WetBand band_;
    int wanted_ = 2, voices_ = 2, next_ = 2;
    float fade_ = 0.0f;
    double phase_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makeChorus() { return std::make_unique<ChorusNode>(); }

}  // namespace engine
