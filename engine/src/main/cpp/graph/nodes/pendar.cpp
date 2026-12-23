// Node Pendar: chorus dan shimmer reverb dalam satu kartu (Tahap 3c).
// Parameter: drift, width, tail, bright, blend, mix. Sejauh ini berisi chorus dan reverb, belum shimmer.
#include <algorithm>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/pendar_chorus.h"
#include "../../dsp/pendar_reverb.h"
#include "../../dsp/soft_limit.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
constexpr int kParams = 6;
}  // namespace

const NodeInfo& pendarInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kParams;
        // drift, width, tail (detik), bright, blend, mix
        i.defaults = {0.45f, 0.7f, 8.0f, 0.7f, 0.5f, 0.5f};
        i.mins = {0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f};
        i.maxs = {1.0f, 1.0f, 20.0f, 1.0f, 1.0f, 1.0f};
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
        for (int k = 0; k < kParams; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return kParams; }

    void setParam(int index, float value) override {
        if (index < 0 || index >= kParams) return;
        const NodeInfo& i = pendarInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) drift_.setTarget(v, kDriftRampFrames);
        if (index == 1) width_.setTarget(v, kDriftRampFrames);
        if (index == 2) tail_ = v;
        if (index == 3) bright_ = v;
        if (index == 2 || index == 3) reverb_.set(tail_, bright_);
        if (index == 4) blend_.setTarget(v);
        if (index == 5) mix_.setTarget(v);
    }

    void prepare() override {
        chorus_.prepare();
        reverb_.prepare();
    }

    void reset() override {
        resetParams();
        chorus_.reset();
        reverb_.reset();
    }

    // RT60 = turun 60 dB; 1,5 kali RT60 = -90 dB.
    int tailFrames() const override { return static_cast<int>((0.2f + 1.5f * tail_) * static_cast<float>(kSampleRate)); }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            float wetL = 0.0f, wetR = 0.0f;
            chorus_.tick(dryL, dryR, drift_.next(), width_.next(), wetL, wetR);
            // Reverb menerima suara asli ditambah chorus.
            float roomL = 0.0f, roomR = 0.0f;
            reverb_.tick(dryL + wetL, dryR + wetR, roomL, roomR);
            const float blend = blend_.next();
            const float chorus = std::min(1.0f, 2.0f * (1.0f - blend));
            const float room = std::min(1.0f, 2.0f * blend);
            const float mix = mix_.next();
            out.l[i] = dryL * (1.0f - mix) + softLimit(chorus * wetL + room * roomL) * mix;
            out.r[i] = dryR * (1.0f - mix) + softLimit(chorus * wetR + room * roomR) * mix;
        }
    }

private:
    void resetParams() {
        drift_.reset(drift_.target());
        width_.reset(width_.target());
        blend_.reset(blend_.target());
        mix_.reset(mix_.target());
    }

    float tail_ = 8.0f, bright_ = 0.7f;
    SmoothedValue drift_, width_, blend_, mix_;
    PendarChorus chorus_;
    PendarReverb reverb_;
};

}  // namespace

std::unique_ptr<Node> makePendar() { return std::make_unique<PendarNode>(); }

}  // namespace engine
