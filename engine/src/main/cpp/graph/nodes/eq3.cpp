// Node EQ3: equalizer parametrik tiga band (low shelf, peaking, high shelf) seri, port dari ParametricEq3Band di :dsp.
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/biquad.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
enum Param { kLowFreq, kLowGain, kMidFreq, kMidGain, kMidQ, kHighFreq, kHighGain, kParamCount };
}

const NodeInfo& eq3Info() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kParamCount;
        //          lowFreq lowGainDb midFreq midGainDb midQ highFreq highGainDb
        i.defaults = {150.0f, 0.0f, 320.0f, 0.0f, 1.2f, 6000.0f, 0.0f};
        i.mins = {40.0f, -18.0f, 100.0f, -18.0f, 0.2f, 1000.0f, -18.0f};
        i.maxs = {1000.0f, 18.0f, 8000.0f, 18.0f, 8.0f, 16000.0f, 18.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr double kShelfQ = 0.7071067811865476;  // Butterworth, sama dengan nilai bawaan EqBandConfig di :dsp
constexpr int kCoeffInterval = 32;

// Gain tepat 0 dB membuat pembuat koefisien memakai bypass; sisa keadaan filter lalu keluar sebagai klik.
double audible(float gainDb) { return gainDb == 0.0f ? 1e-9 : static_cast<double>(gainDb); }

class Eq3Node : public Node {
public:
    Eq3Node() {
        const NodeInfo& i = eq3Info();
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(i.defaults[p]);
            current_[p] = i.defaults[p];
        }
        updateCoeffs();
    }

    int paramCount() const override { return kParamCount; }

    void setParam(int index, float v) override {
        if (index < 0 || index >= kParamCount) return;
        const NodeInfo& i = eq3Info();
        value_[index].setTarget(sanitizeParam(v, i.mins[index], i.maxs[index], i.defaults[index]));
    }

    void prepare() override {}

    void reset() override {
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(value_[p].target());
            current_[p] = value_[p].target();
        }
        updateCoeffs();
        sinceUpdate_ = 0;
        for (int c = 0; c < 2; ++c) {
            low_[c].reset();
            mid_[c].reset();
            high_[c].reset();
        }
    }

    // Band 0 dB saling meniadakan (keluaran = masukan), jadi tidak berekor.
    int tailFrames() const override {
        int frames = 0;
        if (value_[kLowGain].target() != 0.0f)
            frames += decayFrames(makeLowShelf(kSampleRate, value_[kLowFreq].target(), value_[kLowGain].target(), kShelfQ));
        if (value_[kMidGain].target() != 0.0f)
            frames += decayFrames(makePeaking(kSampleRate, value_[kMidFreq].target(), value_[kMidGain].target(),
                                              value_[kMidQ].target()));
        if (value_[kHighGain].target() != 0.0f)
            frames += decayFrames(makeHighShelf(kSampleRate, value_[kHighFreq].target(), value_[kHighGain].target(), kShelfQ));
        return frames;
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            bool ramping = false;
            for (int p = 0; p < kParamCount; ++p) {
                if (value_[p].isRamping()) {
                    current_[p] = value_[p].next();
                    ramping = true;
                }
            }
            if (ramping) {
                bool stillRamping = false;
                for (int p = 0; p < kParamCount; ++p) stillRamping = stillRamping || value_[p].isRamping();
                if (++sinceUpdate_ >= kCoeffInterval || !stillRamping) {
                    sinceUpdate_ = 0;
                    updateCoeffs();
                }
            }
            const double xl = in[0].l[i];
            const double xr = in[0].r[i];
            out.l[i] = static_cast<float>(high_[0].process(mid_[0].process(low_[0].process(xl))));
            out.r[i] = static_cast<float>(high_[1].process(mid_[1].process(low_[1].process(xr))));
        }
    }

private:
    void updateCoeffs() {
        const BiquadCoeffs lo = makeLowShelf(kSampleRate, current_[kLowFreq], audible(current_[kLowGain]), kShelfQ);
        const BiquadCoeffs mid = makePeaking(kSampleRate, current_[kMidFreq], audible(current_[kMidGain]), current_[kMidQ]);
        const BiquadCoeffs hi = makeHighShelf(kSampleRate, current_[kHighFreq], audible(current_[kHighGain]), kShelfQ);
        for (int c = 0; c < 2; ++c) {
            low_[c].set(lo);
            mid_[c].set(mid);
            high_[c].set(hi);
        }
    }

    SmoothedValue value_[kParamCount];
    float current_[kParamCount];
    Biquad low_[2];
    Biquad mid_[2];
    Biquad high_[2];
    int sinceUpdate_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeEq3() { return std::make_unique<Eq3Node>(); }

}  // namespace engine
