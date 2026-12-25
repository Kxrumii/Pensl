// Node HPF: high-pass Butterworth orde 4 (dua biquad bertingkat), port dari HighPassFilter di :dsp.
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/biquad.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& hpfInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 1;
        i.defaults = {85.0f};  // cutoffHz
        i.mins = {20.0f};
        i.maxs = {400.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

// Q kedua seksi Butterworth orde 4, sama dengan :dsp.
constexpr double kQ1 = 0.541196100146197;
constexpr double kQ2 = 1.3065629648763766;
// Koefisien dihitung ulang tiap sekian sampel selama cutoff sedang di-ramp. Penghitung ini per sampel (bukan per
// blok), jadi hasilnya tidak bergantung pada ukuran blok.
constexpr int kCoeffInterval = 32;

class HpfNode : public Node {
public:
    HpfNode() {
        cutoff_.reset(hpfInfo().defaults[0]);
        updateCoeffs(cutoff_.target());
    }

    int paramCount() const override { return 1; }

    void setParam(int index, float value) override {
        if (index != 0) return;
        const NodeInfo& i = hpfInfo();
        cutoff_.setTarget(sanitizeParam(value, i.mins[0], i.maxs[0], i.defaults[0]));
    }

    void prepare() override {}

    void reset() override {
        cutoff_.reset(cutoff_.target());
        updateCoeffs(cutoff_.target());
        sinceUpdate_ = 0;
        for (int c = 0; c < 2; ++c) {
            stage1_[c].reset();
            stage2_[c].reset();
        }
    }

    int tailFrames() const override {
        return decayFrames(makeHighPass(kSampleRate, cutoff_.target(), kQ1)) +
               decayFrames(makeHighPass(kSampleRate, cutoff_.target(), kQ2));
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            if (cutoff_.isRamping()) {
                const float c = cutoff_.next();
                if (++sinceUpdate_ >= kCoeffInterval || !cutoff_.isRamping()) {
                    sinceUpdate_ = 0;
                    updateCoeffs(c);
                }
            }
            const double xl = in[0].l[i];
            const double xr = in[0].r[i];
            out.l[i] = static_cast<float>(stage2_[0].process(stage1_[0].process(xl)));
            out.r[i] = static_cast<float>(stage2_[1].process(stage1_[1].process(xr)));
        }
    }

private:
    void updateCoeffs(float cutoffHz) {
        const BiquadCoeffs a = makeHighPass(kSampleRate, cutoffHz, kQ1);
        const BiquadCoeffs b = makeHighPass(kSampleRate, cutoffHz, kQ2);
        for (int c = 0; c < 2; ++c) {
            stage1_[c].set(a);
            stage2_[c].set(b);
        }
    }

    SmoothedValue cutoff_;
    Biquad stage1_[2];
    Biquad stage2_[2];
    int sinceUpdate_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeHpf() { return std::make_unique<HpfNode>(); }

}  // namespace engine
