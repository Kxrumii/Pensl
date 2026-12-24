// Node Chorus: dua sampai lima suara bertunda termodulasi dengan interpolasi kubik, telat tengah dan laju
// yang sedikit berbeda antar suara, serta offset fase kanan yang aman untuk mono.
// Jumlah suara berganti lewat crossfade 30 ms supaya tidak berbunyi klik.
#include <array>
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

struct Voice {
    float centerMs;
    float rateScale;
    float phase;
    float rightOffset;
};

// Telat tengah dan rasio laju disebar agar tidak berdenyut seragam; offset kanan di rentang kuadratur
// (68..119 derajat) sehingga sinyal tetap lebar tanpa membalik fase saat digabung ke mono.
constexpr std::array<Voice, 5> kVoices = {{
    {13.0f, 1.000f, 0.214f, 0.21f},
    {15.8f, 0.890f, 0.950f, 0.30f},
    {17.4f, 0.855f, 0.022f, 0.25f},
    {11.2f, 1.110f, 0.480f, 0.33f},
    {19.1f, 0.940f, 0.710f, 0.19f},
}};

constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;
constexpr int kMaxFrames = 36 * kSampleRate / 1000;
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
        if (index == 3) width_.setTarget(v);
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
        phases_.fill(0.0);
    }

    int tailFrames() const override { return kMaxFrames; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float rate = rate_.next();
            const float depth = depth_.next();
            const float mix = mix_.next();
            const float width = width_.next();
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            lineL_.write(dryL);
            lineR_.write(dryR);
            const float lowCut = lowCut_.next();
            const float highCut = highCut_.next();
            if (next_ == voices_ && wanted_ != voices_) {
                next_ = wanted_;
                fade_ = 0.0f;
            }
            float wetL = 0.0f, wetR = 0.0f;
            mixVoices(depth, width, voices_, wetL, wetR);
            if (next_ != voices_) {
                fade_ = std::min(1.0f, fade_ + kFadeStep);
                float nextL = 0.0f, nextR = 0.0f;
                mixVoices(depth, width, next_, nextL, nextR);
                wetL += fade_ * (nextL - wetL);
                wetR += fade_ * (nextR - wetR);
                if (fade_ >= 1.0f) voices_ = next_;
            }
            band_.process(wetL, wetR, lowCut, highCut);
            for (size_t k = 0; k < kVoices.size(); ++k) {
                phases_[k] += static_cast<double>(rate * kVoices[k].rateScale) / kSampleRate;
                if (phases_[k] >= 1.0) phases_[k] -= 1.0;
            }
            out.l[i] = dryL * (1.0f - mix) + wetL * mix;
            out.r[i] = dryR * (1.0f - mix) + wetR * mix;
        }
    }

private:
    static float wrapPhase(float p) { return p - std::floor(p); }

    // Bobot 1/sqrt(n) menjaga daya keluaran setara di 2 sampai 5 suara.
    void mixVoices(float depthFrames, float width, int voices, float& outL, float& outR) const {
        static constexpr float kGain[6] = {0.0f, 0.0f, 0.70710678f, 0.57735027f, 0.5f, 0.44721360f};
        const float swing = 0.5f * depthFrames;
        float sumL = 0.0f, sumR = 0.0f;
        for (int k = 0; k < voices; ++k) {
            const Voice& v = kVoices[static_cast<size_t>(k)];
            const float center = v.centerMs * kFramesPerMs;
            const float base = static_cast<float>(phases_[static_cast<size_t>(k)]) + v.phase;
            const float phaseL = wrapPhase(base);
            const float phaseR = width == 0.0f ? phaseL : wrapPhase(base + v.rightOffset * width);
            sumL += lineL_.readCubic(center + swing * fastSin(phaseL));
            sumR += lineR_.readCubic(center + swing * fastSin(phaseR));
        }
        const float gain = kGain[voices];
        outL = gain * sumL;
        outR = gain * sumR;
    }

    void resetParams() {
        voices_ = next_ = wanted_;
        fade_ = 0.0f;
        lowCut_.reset(lowCut_.target());
        highCut_.reset(highCut_.target());
        rate_.reset(rate_.target());
        depth_.reset(depth_.target());
        mix_.reset(mix_.target());
        width_.reset(width_.target());
    }

    SmoothedValue rate_, depth_, mix_, width_, lowCut_, highCut_;
    FracDelay lineL_, lineR_;
    WetBand band_;
    int wanted_ = 2, voices_ = 2, next_ = 2;
    float fade_ = 0.0f;
    std::array<double, 5> phases_{};
};

}  // namespace

std::unique_ptr<Node> makeChorus() { return std::make_unique<ChorusNode>(); }

}  // namespace engine
