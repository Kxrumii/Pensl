#include <algorithm>
#include <cmath>
#include <vector>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/duck.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& delayInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 7;
        // timeMs, feedback, mix, pingPong, lowCutHz, highCutHz, duck (empat terakhir netral pada bawaan)
        i.defaults = {300.0f, 0.35f, 0.3f, 0.0f, 20.0f, 20000.0f, 0.0f};
        i.mins = {1.0f, 0.0f, 0.0f, 0.0f, 20.0f, 500.0f, 0.0f};
        i.maxs = {2000.0f, 0.95f, 1.0f, 1.0f, 2000.0f, 20000.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr int kMaxDelayFrames = 2000 * kSampleRate / 1000;  // 2000 ms
constexpr int kBufferSize = kMaxDelayFrames + 8;
constexpr int kMaxTailFrames = 10 * kSampleRate;
constexpr float kFramesPerMs = static_cast<float>(kSampleRate) / 1000.0f;

class DelayNode : public Node {
public:
    DelayNode() {
        const NodeInfo& i = delayInfo();
        time_.reset(i.defaults[0] * kFramesPerMs);
        feedback_.reset(i.defaults[1]);
        mix_.reset(i.defaults[2]);
        for (int k = 3; k < 7; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        pingPong_.reset(pingPong_.target());
        lowCut_.reset(lowCut_.target());
        highCut_.reset(highCut_.target());
        duck_.reset(duck_.target());
    }

    int paramCount() const override { return 7; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 6) return;
        const NodeInfo& i = delayInfo();
        const float v = sanitizeParam(value, i.mins[index], i.maxs[index], i.defaults[index]);
        if (index == 0) time_.setTarget(v * kFramesPerMs);
        if (index == 1) feedback_.setTarget(v);
        if (index == 2) mix_.setTarget(v);
        if (index == 3) pingPong_.setTarget(v);
        if (index == 4) lowCut_.setTarget(v);
        if (index == 5) highCut_.setTarget(v);
        if (index == 6) duck_.setTarget(v);
    }

    void prepare() override {
        bufL_.assign(kBufferSize, 0.0f);
        bufR_.assign(kBufferSize, 0.0f);
        write_ = 0;
    }

    void reset() override {
        std::fill(bufL_.begin(), bufL_.end(), 0.0f);
        std::fill(bufR_.begin(), bufR_.end(), 0.0f);
        write_ = 0;
        time_.reset(time_.target());
        feedback_.reset(feedback_.target());
        mix_.reset(mix_.target());
        pingPong_.reset(pingPong_.target());
        lowCut_.reset(lowCut_.target());
        highCut_.reset(highCut_.target());
        duck_.reset(duck_.target());
        lowL_ = lowR_ = highL_ = highR_ = 0.0f;
        ducker_.reset();
    }

    int tailFrames() const override {
        const int delayFrames = static_cast<int>(std::lround(time_.target()));
        const double fb = feedback_.target();
        if (fb <= 0.0) return std::min(delayFrames, kMaxTailFrames);
        // Ulangan sampai ekor turun di bawah -90 dB (10^-4.5), ditambah satu putaran.
        const double repeats = std::ceil(std::log(std::pow(10.0, -4.5)) / std::log(fb)) + 1.0;
        const double total = repeats * delayFrames;
        return static_cast<int>(std::min(total, static_cast<double>(kMaxTailFrames)));
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float d = time_.next();
            const float fb = feedback_.next();
            const float mix = mix_.next();

            float rp = static_cast<float>(write_) - d;
            if (rp < 0.0f) rp += static_cast<float>(kBufferSize);
            const int i0 = static_cast<int>(rp);
            const float frac = rp - static_cast<float>(i0);
            const int a = i0 % kBufferSize;
            const int b = (a + 1) % kBufferSize;
            float wetL = bufL_[a] * (1.0f - frac) + bufL_[b] * frac;
            float wetR = bufR_[a] * (1.0f - frac) + bufR_[b] * frac;

            // Filter di jalur umpan balik: tiap ulangan tersaring sekali lagi. Pada nilai ujung filter dilewati.
            const float lowCut = lowCut_.next();
            const float highCut = highCut_.next();
            if (lowCut > kLowCutOff) {
                const float c = onePole(lowCut);
                wetL = highPass(wetL, lowL_, c);
                wetR = highPass(wetR, lowR_, c);
            }
            if (highCut < kHighCutOff) {
                const float c = onePole(highCut);
                wetL = lowPass(wetL, highL_, c);
                wetR = lowPass(wetR, highR_, c);
            }

            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            float writeL = dryL + fb * wetL;
            float writeR = dryR + fb * wetR;
            const float pp = pingPong_.next();
            if (pp > 0.0f) {
                // Ping-pong: masukan mono ke kiri, umpan balik menyilang.
                writeL += pp * (0.5f * (dryL + dryR) + fb * wetR - writeL);
                writeR += pp * (fb * wetL - writeR);
            }
            bufL_[write_] = writeL;
            bufR_[write_] = writeR;
            write_ = (write_ + 1) % kBufferSize;

            const float duck = duck_.next();
            const float g = ducker_.gain(dryL, dryR, duck);
            out.l[i] = dryL * (1.0f - mix) + wetL * g * mix;
            out.r[i] = dryR * (1.0f - mix) + wetR * g * mix;
        }
    }

private:
    static constexpr float kLowCutOff = 20.5f;
    static constexpr float kHighCutOff = 19999.0f;

    static float onePole(float hz) { return 1.0f - std::exp(-6.2831853f * hz / static_cast<float>(kSampleRate)); }
    static float lowPass(float x, float& state, float c) {
        state += c * (x - state);
        if (std::fabs(state) < 1e-20f) state = 0.0f;
        return state;
    }
    static float highPass(float x, float& state, float c) { return x - lowPass(x, state, c); }

    std::vector<float> bufL_, bufR_;
    int write_ = 0;
    SmoothedValue time_, feedback_, mix_, pingPong_, lowCut_, highCut_, duck_;
    float lowL_ = 0.0f, lowR_ = 0.0f, highL_ = 0.0f, highR_ = 0.0f;
    Ducker ducker_;
};

}  // namespace

std::unique_ptr<Node> makeDelay() { return std::make_unique<DelayNode>(); }

}  // namespace engine
