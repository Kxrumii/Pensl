// Node Reverb: pre-delay → FDN → pembatas frekuensi wet → width → ducking → mix.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/duck.h"
#include "../../dsp/fdn_reverb.h"
#include "../../dsp/feed_loop.h"
#include "../../dsp/soft_limit.h"
#include "../../dsp/frac_delay.h"
#include "../../dsp/wet_band.h"
#include "../../dsp/xfade_delay.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& reverbInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 10;
        // size, decayS, damping, preDelayMs, width, mix, lowCutHz, highCutHz, duck, feed
        i.defaults = {0.5f, 2.0f, 0.5f, 20.0f, 1.0f, 0.25f, 20.0f, 20000.0f, 0.0f, 0.0f};
        i.mins = {0.0f, 0.2f, 0.0f, 0.0f, 0.0f, 0.0f, 20.0f, 500.0f, 0.0f, 0.0f};
        i.maxs = {1.0f, 12.0f, 1.0f, 250.0f, 1.0f, 1.0f, 2000.0f, 20000.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr int kParams = 10;
constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;
constexpr int kMaxPreDelay = 250 * kSampleRate / 1000;
constexpr int kMaxTailFrames = 20 * kSampleRate;

class ReverbNode : public Node {
public:
    ReverbNode() {
        const NodeInfo& i = reverbInfo();
        for (int k = 0; k < kParams; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return kParams; }

    void setParam(int index, float value) override {
        if (index < 0 || index >= kParams) return;
        const NodeInfo& i = reverbInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) size_ = v;
        if (index == 1) decay_ = v;
        if (index == 2) damping_ = v;
        if (index <= 2) reverb_.set(size_, decay_, damping_);
        if (index == 3) preDelay_.setTarget(v * kFramesPerMs);
        if (index == 4) width_.setTarget(v);
        if (index == 5) mix_.setTarget(v);
        if (index == 6) lowCut_.setTarget(v);
        if (index == 7) highCut_.setTarget(v);
        if (index == 8) duck_.setTarget(v);
        if (index == 9) feed_.setTarget(v);
    }

    void prepare() override {
        preL_.prepare(kMaxPreDelay);
        preR_.prepare(kMaxPreDelay);
        reverb_.prepare();
        feedLoop_.prepare();
    }

    void reset() override {
        resetParams();
        preL_.reset();
        preR_.reset();
        reverb_.reset();
        band_.reset();
        ducker_.reset();
        feedLoop_.reset();
        returnL_ = returnR_ = 0.0f;
    }

    int tailFrames() const override {
        // RT60 = turun 60 dB; 1,5 kali RT60 = -90 dB.
        const float total = preDelay_.target() + 1.5f * decay_ * static_cast<float>(kSampleRate);
        return std::min(static_cast<int>(total * (1.0f + feed_.target())), kMaxTailFrames);
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        // Diputuskan sekali per blok: parameter hanya berubah di antara blok.
        if (preDelay_.idle())
            render<false>(in, out, frames);
        else
            render<true>(in, out, frames);
    }

private:
    template <bool kFading>
    void render(const StereoIn* in, StereoOut out, int frames) {
        const float still = preDelay_.current();
        for (int i = 0; i < frames; ++i) {
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            XfadeDelay::Tap tap{still, still, 0.0f};
            if constexpr (kFading) tap = preDelay_.next();
            preL_.write(dryL);
            preR_.write(dryR);
            float wetL = 0.0f, wetR = 0.0f;
            float inL = preL_.read(tap.from), inR = preR_.read(tap.from);
            if (kFading && tap.mix > 0.0f) {
                inL += tap.mix * (preL_.read(tap.to) - inL);
                inR += tap.mix * (preR_.read(tap.to) - inR);
            }
            const float amount = feed_.next();
            const float feed = reverb_.feedGain(amount);
            reverb_.tick(inL + feed * returnL_, inR + feed * returnR_, wetL, wetR);
            if (amount > 0.0f) {
                returnL_ = wetL;
                returnR_ = wetR;
                feedLoop_.tick(returnL_, returnR_);
                returnL_ = std::tanh(returnL_);
                returnR_ = std::tanh(returnR_);
            } else {
                feedLoop_.write(wetL, wetR);
                returnL_ = returnR_ = 0.0f;
            }
            const float lowCut = lowCut_.next();
            const float highCut = highCut_.next();
            band_.process(wetL, wetR, lowCut, highCut);
            const float width = width_.next();
            const float mid = 0.5f * (wetL + wetR);
            const float side = 0.5f * (wetL - wetR) * width;
            const float g = ducker_.gain(dryL, dryR, duck_.next());
            const float mix = mix_.next();
            const float makeup = reverb_.makeup();
            out.l[i] = dryL * (1.0f - mix) + softLimit((mid + side) * makeup) * g * mix;
            out.r[i] = dryR * (1.0f - mix) + softLimit((mid - side) * makeup) * g * mix;
        }
    }

    void resetParams() {
        preDelay_.reset(preDelay_.target());
        width_.reset(width_.target());
        mix_.reset(mix_.target());
        lowCut_.reset(lowCut_.target());
        highCut_.reset(highCut_.target());
        duck_.reset(duck_.target());
        feed_.reset(feed_.target());
    }

    float size_ = 0.5f, decay_ = 2.0f, damping_ = 0.5f;
    XfadeDelay preDelay_;
    SmoothedValue width_, mix_, lowCut_, highCut_, duck_, feed_;
    float returnL_ = 0.0f, returnR_ = 0.0f;
    FeedLoop feedLoop_;
    FracDelay preL_, preR_;
    FdnReverb reverb_;
    WetBand band_;
    Ducker ducker_;
};

}  // namespace

std::unique_ptr<Node> makeReverb() { return std::make_unique<ReverbNode>(); }

}  // namespace engine
