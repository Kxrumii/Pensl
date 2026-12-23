// Node Doubler: dua salinan bertunda, masing-masing sedikit melenceng nadanya (waktu tunda bergerak pelan),
// ditempatkan kiri dan kanan.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/frac_delay.h"
#include "../../dsp/lfo.h"
#include "../../dsp/xfade_delay.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& doublerInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 4;
        i.defaults = {25.0f, 8.0f, 0.5f, 1.0f};  // delayMs, detuneCents, mix, width
        i.mins = {5.0f, 0.0f, 0.0f, 0.0f};
        i.maxs = {60.0f, 30.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;
constexpr int kMaxFrames = 100 * kSampleRate / 1000;
constexpr float kSecondVoiceMs = 1.5f;  // suara kanan sedikit lebih lambat
constexpr double kRateL = 0.5;
constexpr double kRateR = 0.43;

class DoublerNode : public Node {
public:
    DoublerNode() {
        const NodeInfo& i = doublerInfo();
        for (int k = 0; k < 4; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return 4; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 3) return;
        const NodeInfo& i = doublerInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) delay_.setTarget(v * kFramesPerMs);
        // Amplitudo modulasi tunda (frame pada 0,5 Hz) yang menghasilkan penyimpangan nada sebesar v cent.
        if (index == 1) {
            const double deviation = std::pow(2.0, v / 1200.0) - 1.0;
            sweep_.setTarget(static_cast<float>(deviation * kSampleRate / (2.0 * 3.14159265358979 * kRateL)));
        }
        if (index == 2) mix_.setTarget(v);
        if (index == 3) width_.setTarget(v);
    }

    void prepare() override {
        lineL_.prepare(kMaxFrames);
        lineR_.prepare(kMaxFrames);
    }

    void reset() override {
        resetParams();
        lineL_.reset();
        lineR_.reset();
        phaseL_ = 0.0;
        phaseR_ = 0.5;
    }

    int tailFrames() const override { return kMaxFrames; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        // Diputuskan sekali per blok: parameter hanya berubah di antara blok.
        if (delay_.idle())
            render<false>(in, out, frames);
        else
            render<true>(in, out, frames);
    }

private:
    template <bool kFading>
    void render(const StereoIn* in, StereoOut out, int frames) {
        const float still = delay_.current();
        for (int i = 0; i < frames; ++i) {
            XfadeDelay::Tap base{still, still, 0.0f};
            if constexpr (kFading) base = delay_.next();
            const float sweep = sweep_.next();
            const float mix = mix_.next();
            const float width = width_.next();
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            lineL_.write(dryL);
            lineR_.write(dryR);
            const float v1 = voice<kFading>(lineL_, base, sweep * fastSin(static_cast<float>(phaseL_)));
            const float v2 = voice<kFading>(lineR_, base, kSecondVoiceMs * kFramesPerMs + sweep * fastSin(static_cast<float>(phaseR_)));
            advance(phaseL_, kRateL);
            advance(phaseR_, kRateR);
            const float center = 0.5f * (v1 + v2);
            const float wetL = center + width * (v1 - center);
            const float wetR = center + width * (v2 - center);
            out.l[i] = dryL * (1.0f - mix) + wetL * mix;
            out.r[i] = dryR * (1.0f - mix) + wetR * mix;
        }
    }

    template <bool kFading>
    static float voice(const FracDelay& line, const XfadeDelay::Tap& base, float offset) {
        const float from = line.read(std::max(0.0f, base.from + offset));
        if (!kFading || base.mix <= 0.0f) return from;
        return from + base.mix * (line.read(std::max(0.0f, base.to + offset)) - from);
    }

    static void advance(double& phase, double hz) {
        phase += hz / kSampleRate;
        if (phase >= 1.0) phase -= 1.0;
    }

    void resetParams() {
        delay_.reset(delay_.target());
        sweep_.reset(sweep_.target());
        mix_.reset(mix_.target());
        width_.reset(width_.target());
    }

    XfadeDelay delay_;
    SmoothedValue sweep_, mix_, width_;
    FracDelay lineL_, lineR_;
    double phaseL_ = 0.0, phaseR_ = 0.5;
};

}  // namespace

std::unique_ptr<Node> makeDoubler() { return std::make_unique<DoublerNode>(); }

}  // namespace engine
