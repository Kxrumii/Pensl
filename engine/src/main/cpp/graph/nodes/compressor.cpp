// Node Kompresor: feed-forward soft-knee kuadratik (Giannoulis dkk., 2012) di domain dB, stereo-linked.
// Port dari DynamicRangeCompressor di :dsp.
#include <algorithm>
#include <cmath>

#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/db_util.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
enum Param { kThreshold, kRatio, kKnee, kAttack, kRelease, kMakeup, kParamCount };
}

const NodeInfo& compressorInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kParamCount;
        //          thresholdDb ratio kneeDb attackMs releaseMs makeupDb
        i.defaults = {-18.0f, 2.2f, 6.0f, 10.0f, 120.0f, 0.0f};
        i.mins = {-60.0f, 1.0f, 0.0f, 0.1f, 5.0f, -12.0f};
        i.maxs = {0.0f, 20.0f, 24.0f, 200.0f, 2000.0f, 24.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class CompressorNode : public Node {
public:
    CompressorNode() {
        const NodeInfo& i = compressorInfo();
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(i.defaults[p]);
            current_[p] = i.defaults[p];
        }
        updateAlphas();
    }

    int paramCount() const override { return kParamCount; }

    void setParam(int index, float v) override {
        if (index < 0 || index >= kParamCount) return;
        const NodeInfo& i = compressorInfo();
        value_[index].setTarget(sanitizeParam(v, i.mins[index], i.maxs[index], i.defaults[index]));
    }

    void prepare() override {}

    void reset() override {
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(value_[p].target());
            current_[p] = value_[p].target();
        }
        updateAlphas();
        smoothedGrDb_ = 0.0;
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            bool changed = false;
            for (int p = 0; p < kParamCount; ++p) {
                if (value_[p].isRamping()) {
                    current_[p] = value_[p].next();
                    changed = true;
                }
            }
            if (changed) updateAlphas();

            const double l = in[0].l[i];
            const double r = in[0].r[i];
            // Detektor stereo-linked: kanal yang lebih keras menentukan reduksi untuk keduanya.
            const double xDb = toDb(std::max(std::fabs(l), std::fabs(r)));
            const double targetGrDb = gainReductionDb(xDb);

            smoothedGrDb_ = (targetGrDb > smoothedGrDb_)
                                ? alphaAttack_ * smoothedGrDb_ + (1.0 - alphaAttack_) * targetGrDb
                                : alphaRelease_ * smoothedGrDb_ + (1.0 - alphaRelease_) * targetGrDb;
            // Membuang sisa peluruhan eksponensial sebelum menjadi denormal.
            if (smoothedGrDb_ < 1e-20) smoothedGrDb_ = 0.0;

            const double gain = fromDb(-smoothedGrDb_ + current_[kMakeup]);
            out.l[i] = static_cast<float>(l * gain);
            out.r[i] = static_cast<float>(r * gain);
        }
    }

private:
    void updateAlphas() {
        alphaAttack_ = std::exp(-1.0 / (static_cast<double>(current_[kAttack]) * 0.001 * kSampleRate));
        alphaRelease_ = std::exp(-1.0 / (static_cast<double>(current_[kRelease]) * 0.001 * kSampleRate));
    }

    // Sama dengan DynamicRangeCompressor.computeGainReductionDb.
    double gainReductionDb(double inputDb) const {
        const double overshoot = inputDb - current_[kThreshold];
        const double slope = 1.0 - 1.0 / current_[kRatio];
        const double knee = current_[kKnee];
        if (knee <= 0.0) return overshoot > 0.0 ? overshoot * slope : 0.0;
        const double halfKnee = knee * 0.5;
        if (overshoot <= -halfKnee) return 0.0;
        if (overshoot >= halfKnee) return overshoot * slope;
        const double delta = overshoot + halfKnee;
        return slope * (delta * delta) / (2.0 * knee);
    }

    SmoothedValue value_[kParamCount];
    float current_[kParamCount];
    double alphaAttack_ = 0.0;
    double alphaRelease_ = 0.0;
    double smoothedGrDb_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makeCompressor() { return std::make_unique<CompressorNode>(); }

}  // namespace engine
