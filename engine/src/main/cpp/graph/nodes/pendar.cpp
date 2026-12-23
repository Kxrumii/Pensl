// Node Pendar: chorus dan shimmer reverb dalam satu kartu (Tahap 3c). Parameter: drift, width, mix.
// Modul 1 berisi chorusnya saja.
#include <algorithm>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/pendar_chorus.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& pendarInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 3;
        i.defaults = {0.45f, 0.7f, 0.5f};
        i.mins = {0.0f, 0.0f, 0.0f};
        i.maxs = {1.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

// Perubahan goyang menggeser telat, jadi diramp lebih lama supaya nadanya tidak melonjak.
constexpr int kDriftRampFrames = kSampleRate / 4;

class PendarNode : public Node {
public:
    PendarNode() {
        const NodeInfo& i = pendarInfo();
        drift_.reset(i.defaults[0]);
        width_.reset(i.defaults[1]);
        mix_.reset(i.defaults[2]);
    }

    int paramCount() const override { return 3; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 2) return;
        const NodeInfo& i = pendarInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) drift_.setTarget(v, kDriftRampFrames);
        if (index == 1) width_.setTarget(v, kDriftRampFrames);
        if (index == 2) mix_.setTarget(v);
    }

    void prepare() override { chorus_.prepare(); }

    void reset() override {
        drift_.reset(drift_.target());
        width_.reset(width_.target());
        mix_.reset(mix_.target());
        chorus_.reset();
    }

    int tailFrames() const override { return kSampleRate / 5; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            float wetL = 0.0f, wetR = 0.0f;
            chorus_.tick(dryL, dryR, drift_.next(), width_.next(), wetL, wetR);
            const float mix = mix_.next();
            out.l[i] = dryL * (1.0f - mix) + wetL * mix;
            out.r[i] = dryR * (1.0f - mix) + wetR * mix;
        }
    }

private:
    SmoothedValue drift_, width_, mix_;
    PendarChorus chorus_;
};

}  // namespace

std::unique_ptr<Node> makePendar() { return std::make_unique<PendarNode>(); }

}  // namespace engine
