// Node Expander: downward soft-knee expander stereo-linked, port dari SoftExpander di :dsp.
#include <algorithm>
#include <cmath>

#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/db_util.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
enum Param { kThreshold, kRatio, kMaxRange, kKnee, kAttack, kRelease, kParamCount };
}

const NodeInfo& expanderInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kParamCount;
        //          thresholdDb ratio maxRangeDb kneeDb attackMs releaseMs
        i.defaults = {-44.0f, 2.2f, 14.0f, 6.0f, 5.0f, 140.0f};
        i.mins = {-80.0f, 1.0f, 0.0f, 0.0f, 0.1f, 5.0f};
        i.maxs = {0.0f, 10.0f, 40.0f, 24.0f, 100.0f, 2000.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class ExpanderNode : public Node {
public:
    ExpanderNode() {
        const NodeInfo& i = expanderInfo();
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(i.defaults[p]);
            current_[p] = i.defaults[p];
        }
        updateAlphas();
    }

    int paramCount() const override { return kParamCount; }

    void setParam(int index, float v) override {
        if (index < 0 || index >= kParamCount) return;
        const NodeInfo& i = expanderInfo();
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
            // Detektor stereo-linked: kanal yang lebih keras menentukan gain untuk keduanya.
            const double xDb = toDb(std::max(std::fabs(l), std::fabs(r)));
            const double targetGrDb = gainReductionDb(xDb);

            // Attack cepat saat suara membuka gate (reduksi turun ke 0), release lebih lambat saat jeda.
            smoothedGrDb_ = (targetGrDb < smoothedGrDb_)
                                ? alphaAttack_ * smoothedGrDb_ + (1.0 - alphaAttack_) * targetGrDb
                                : alphaRelease_ * smoothedGrDb_ + (1.0 - alphaRelease_) * targetGrDb;
            // Membuang sisa peluruhan eksponensial sebelum menjadi denormal (CPU lambat dan hasil tak konsisten).
            if (smoothedGrDb_ < 1e-20) smoothedGrDb_ = 0.0;

            const double gain = fromDb(-smoothedGrDb_);
            out.l[i] = static_cast<float>(l * gain);
            out.r[i] = static_cast<float>(r * gain);
        }
    }

private:
    void updateAlphas() {
        alphaAttack_ = std::exp(-1.0 / (static_cast<double>(current_[kAttack]) * 0.001 * kSampleRate));
        alphaRelease_ = std::exp(-1.0 / (static_cast<double>(current_[kRelease]) * 0.001 * kSampleRate));
    }

    // Sama dengan SoftExpander.computeGainReductionDb.
    double gainReductionDb(double inputDb) const {
        const double threshold = current_[kThreshold];
        const double ratio = current_[kRatio];
        const double maxRange = current_[kMaxRange];
        const double knee = current_[kKnee];
        const double slope = 1.0 - 1.0 / ratio;
        if (slope <= 0.0 || maxRange <= 0.0) return 0.0;

        double raw;
        if (knee <= 0.0) {
            raw = inputDb < threshold ? (threshold - inputDb) * slope : 0.0;
        } else {
            const double halfKnee = knee * 0.5;
            const double upper = threshold + halfKnee;
            const double lower = threshold - halfKnee;
            if (inputDb >= upper) {
                raw = 0.0;
            } else if (inputDb <= lower) {
                raw = (threshold - inputDb) * slope;
            } else {
                const double delta = upper - inputDb;
                raw = slope * (delta * delta) / (2.0 * knee);
            }
        }
        return std::max(std::min(raw, maxRange), 0.0);
    }

    SmoothedValue value_[kParamCount];
    float current_[kParamCount];
    double alphaAttack_ = 0.0;
    double alphaRelease_ = 0.0;
    double smoothedGrDb_ = 0.0;
};

}  // namespace

std::unique_ptr<Node> makeExpander() { return std::make_unique<ExpanderNode>(); }

}  // namespace engine
