// Node Vibrato: garis tunda yang panjangnya berayun, sehingga nada naik turun sebesar depthCents.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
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

constexpr float kFadeStep = 1.0f / (0.04f * static_cast<float>(kSampleRate));

// Satu ayunan dengan laju dan simpangan tetap.
struct Sweep {
    float rate = 0.0f, cents = 0.0f, swing = 0.0f;
    double phase = 0.0;

    void set(float newRate, float newCents) {
        rate = newRate;
        cents = newCents;
        // Kemiringan tunda = simpangan rasio nada, jadi ayunan = (rasio - 1) * fs / (2 pi laju).
        const float ratio = std::exp(cents * (0.69314718f / 1200.0f)) - 1.0f;
        swing = std::min(ratio * static_cast<float>(kSampleRate) / (6.2831853f * rate), kMaxSwing);
    }

    float delay() const { return 2.0f + swing * (1.0f + fastSin(static_cast<float>(phase))); }

    void advance() {
        phase += static_cast<double>(rate) / kSampleRate;
        if (phase >= 1.0) phase -= 1.0;
    }
};

class VibratoNode : public Node {
public:
    VibratoNode() { reset(); }

    int paramCount() const override { return 2; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 1) return;
        const NodeInfo& i = vibratoInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) rate_ = v;
        if (index == 1) cents_ = v;
    }

    void prepare() override {
        lineL_.prepare(kMaxFrames);
        lineR_.prepare(kMaxFrames);
    }

    void reset() override {
        now_ = Sweep{};
        now_.set(rate_, cents_);
        fading_ = false;
        fade_ = 0.0f;
        lineL_.reset();
        lineR_.reset();
    }

    // Titik tengah ayunan bergoyang, tapi tunda tetap 2 sampelnya dikompensasi graf.
    int latencyFrames() const override { return 2; }
    int tailFrames() const override { return kMaxFrames; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            // Mengubah simpangan langsung akan menggeser titik baca jauh dalam sekejap (lonjakan nada).
            if (!fading_ && (rate_ != now_.rate || cents_ != now_.cents)) {
                next_ = now_;
                next_.set(rate_, cents_);
                fading_ = true;
                fade_ = 0.0f;
            }
            lineL_.write(in[0].l[i]);
            lineR_.write(in[0].r[i]);
            const float delay = now_.delay();
            float l = lineL_.readCubic(delay);
            float r = lineR_.readCubic(delay);
            now_.advance();
            if (fading_) {
                fade_ = std::min(1.0f, fade_ + kFadeStep);
                const float other = next_.delay();
                l += fade_ * (lineL_.readCubic(other) - l);
                r += fade_ * (lineR_.readCubic(other) - r);
                next_.advance();
                if (fade_ >= 1.0f) {
                    now_ = next_;
                    fading_ = false;
                }
            }
            out.l[i] = l;
            out.r[i] = r;
        }
    }

private:
    float rate_ = 5.0f, cents_ = 20.0f;
    Sweep now_, next_;
    bool fading_ = false;
    float fade_ = 0.0f;
    FracDelay lineL_, lineR_;
};

}  // namespace

std::unique_ptr<Node> makeVibrato() { return std::make_unique<VibratoNode>(); }

}  // namespace engine
