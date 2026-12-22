// Node Filter: LP, HP, atau BP (state variable) dengan LFO pada cutoff.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/lfo.h"
#include "../../dsp/svf.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& filterInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 5;
        i.defaults = {0.0f, 1200.0f, 0.707f, 0.5f, 0.0f};  // mode, cutoffHz, q, lfoRateHz, lfoDepthOct
        i.mins = {0.0f, 20.0f, 0.3f, 0.01f, 0.0f};
        i.maxs = {2.0f, 20000.0f, 12.0f, 20.0f, 4.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

// Koefisien dihitung ulang tiap sekian sampel (dihitung per sampel, bukan per blok).
constexpr int kCoeffInterval = 16;

class FilterNode : public Node {
public:
    FilterNode() {
        const NodeInfo& i = filterInfo();
        for (int k = 0; k < 5; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        reset();
    }

    int paramCount() const override { return 5; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 4) return;
        const NodeInfo& i = filterInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) mode_.setTarget(std::round(v));
        if (index == 1) cutoff_.setTarget(v);
        if (index == 2) q_.setTarget(v);
        if (index == 3) rate_.setTarget(v);
        if (index == 4) depth_.setTarget(v);
    }

    void prepare() override {}

    void reset() override {
        mode_.reset(mode_.target());
        cutoff_.reset(cutoff_.target());
        q_.reset(q_.target());
        rate_.reset(rate_.target());
        depth_.reset(depth_.target());
        lfo_.reset(0.0f);
        countdown_ = 0;
        for (auto& f : svf_) f.reset();
    }

    int tailFrames() const override {
        // Waktu dering sampai -80 dB pada cutoff terendah yang dicapai LFO.
        const double low = std::max(20.0, cutoff_.target() * std::pow(2.0, -static_cast<double>(depth_.target())));
        const double seconds = 9.2 * q_.target() / (3.14159265358979 * low);
        return static_cast<int>(std::min(seconds + 0.01, 20.0) * kSampleRate);
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float mode = mode_.next();
            const float cutoff = cutoff_.next();
            const float q = q_.next();
            lfo_.setRate(rate_.next());
            const float depth = depth_.next();
            const float mod = lfo_.next();
            if (--countdown_ < 0) {
                countdown_ = kCoeffInterval - 1;
                const float hz = depth > 0.0f ? cutoff * std::exp2(mod * depth) : cutoff;
                for (auto& f : svf_) f.set(hz, q);
            }
            // Bobot LP/BP/HP: perpindahan mode diramp, tidak melompat.
            const float wl = std::max(0.0f, 1.0f - std::fabs(mode));
            const float wh = std::max(0.0f, 1.0f - std::fabs(mode - 1.0f));
            const float wb = std::max(0.0f, 1.0f - std::fabs(mode - 2.0f));
            const float input[2] = {in[0].l[i], in[0].r[i]};
            float y[2];
            for (int c = 0; c < 2; ++c) {
                float lp, bp, hp;
                svf_[c].tick(input[c], lp, bp, hp);
                y[c] = wl * lp + wh * hp + wb * bp;
            }
            out.l[i] = y[0];
            out.r[i] = y[1];
        }
    }

private:
    SmoothedValue mode_, cutoff_, q_, rate_, depth_;
    Lfo lfo_;
    Svf svf_[2];
    int countdown_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeFilter() { return std::make_unique<FilterNode>(); }

}  // namespace engine
