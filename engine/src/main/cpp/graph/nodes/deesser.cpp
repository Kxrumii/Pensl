// Node De-esser: reduksi sibilansi split-band stereo-linked, port dari DeEsser di :dsp.
#include <algorithm>
#include <cmath>

#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/biquad.h"
#include "../../dsp/db_util.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
enum Param { kCenter, kQ, kThreshold, kMaxReduction, kAttack, kRelease, kParamCount };
constexpr int kCoeffInterval = 32;
}

const NodeInfo& deEsserInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kParamCount;
        //          centerFreqHz q    thresholdDb maxReductionDb attackMs releaseMs
        i.defaults = {6500.0f, 1.6f, -22.0f, 6.0f, 2.0f, 45.0f};
        i.mins = {2000.0f, 0.3f, -60.0f, 0.0f, 0.1f, 5.0f};
        i.maxs = {12000.0f, 8.0f, 0.0f, 24.0f, 50.0f, 500.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class DeEsserNode : public Node {
public:
    DeEsserNode() {
        const NodeInfo& i = deEsserInfo();
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(i.defaults[p]);
            current_[p] = i.defaults[p];
        }
        updateBandPass();
        updateAlphas();
    }

    int paramCount() const override { return kParamCount; }

    void setParam(int index, float v) override {
        if (index < 0 || index >= kParamCount) return;
        const NodeInfo& i = deEsserInfo();
        value_[index].setTarget(sanitizeParam(v, i.mins[index], i.maxs[index], i.defaults[index]));
    }

    void prepare() override {}

    void reset() override {
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(value_[p].target());
            current_[p] = value_[p].target();
        }
        updateBandPass();
        updateAlphas();
        sinceUpdate_ = 0;
        smoothedReductionDb_ = 0.0;
        band_[0].reset();
        band_[1].reset();
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            bool bandChanged = false;
            bool alphaChanged = false;
            for (int p = 0; p < kParamCount; ++p) {
                if (!value_[p].isRamping()) continue;
                current_[p] = value_[p].next();
                if (p == kCenter || p == kQ) bandChanged = true;
                if (p == kAttack || p == kRelease) alphaChanged = true;
            }
            if (bandChanged) {
                // Koefisien band-pass dihitung ulang tiap 32 sampel (per sampel, bukan per blok) dan pada ujung ramp.
                const bool endOfRamp = !value_[kCenter].isRamping() && !value_[kQ].isRamping();
                if (++sinceUpdate_ >= kCoeffInterval || endOfRamp) {
                    sinceUpdate_ = 0;
                    updateBandPass();
                }
            }
            if (alphaChanged) updateAlphas();

            const double xl = in[0].l[i];
            const double xr = in[0].r[i];
            const double sibL = band_[0].process(xl);
            const double sibR = band_[1].process(xr);
            // Detektor stereo-linked pada sibilansi kedua kanal.
            const double sibDb = toDb(std::max(std::fabs(sibL), std::fabs(sibR)));
            const double overshoot = sibDb - current_[kThreshold];
            const double targetDb = overshoot > 0.0 ? std::min(overshoot * 0.75, static_cast<double>(current_[kMaxReduction])) : 0.0;

            smoothedReductionDb_ = (targetDb > smoothedReductionDb_)
                                       ? alphaAttack_ * smoothedReductionDb_ + (1.0 - alphaAttack_) * targetDb
                                       : alphaRelease_ * smoothedReductionDb_ + (1.0 - alphaRelease_) * targetDb;
            // Membuang sisa peluruhan eksponensial sebelum menjadi denormal.
            if (smoothedReductionDb_ < 1e-20) smoothedReductionDb_ = 0.0;

            const double bandGain = fromDb(-smoothedReductionDb_);
            out.l[i] = static_cast<float>(xl - sibL * (1.0 - bandGain));
            out.r[i] = static_cast<float>(xr - sibR * (1.0 - bandGain));
        }
    }

private:
    void updateBandPass() {
        const BiquadCoeffs c = makeBandPass(kSampleRate, current_[kCenter], current_[kQ]);
        band_[0].set(c);
        band_[1].set(c);
    }

    void updateAlphas() {
        alphaAttack_ = std::exp(-1.0 / (static_cast<double>(current_[kAttack]) * 0.001 * kSampleRate));
        alphaRelease_ = std::exp(-1.0 / (static_cast<double>(current_[kRelease]) * 0.001 * kSampleRate));
    }

    SmoothedValue value_[kParamCount];
    float current_[kParamCount];
    Biquad band_[2];
    double alphaAttack_ = 0.0;
    double alphaRelease_ = 0.0;
    double smoothedReductionDb_ = 0.0;
    int sinceUpdate_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeDeEsser() { return std::make_unique<DeEsserNode>(); }

}  // namespace engine
