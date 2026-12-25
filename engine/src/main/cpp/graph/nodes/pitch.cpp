// Node Pitch (granular, tanpa latensi) dan Pitch HQ (Signalsmith, latensi dilaporkan).
#include <algorithm>
#include <array>
#include <cmath>
#include <type_traits>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/frac_delay.h"
#include "../../dsp/granular_pitch.h"
#include "../../dsp/stretch_pitch.h"
#include "builtin_nodes.h"

namespace engine {

namespace {

NodeInfo makePitchInfo() {
    NodeInfo i;
    i.paramCount = 3;
    i.defaults = {0.0f, 0.0f, 1.0f};  // semitones, cents, mix
    i.mins = {-12.0f, -100.0f, 0.0f};
    i.maxs = {12.0f, 100.0f, 1.0f};
    i.maxInputs = 1;
    return i;
}

template <class Shifter>
class PitchNode : public Node {
public:
    PitchNode() {
        mix_.reset(1.0f);
        applyRatio();
    }

    int paramCount() const override { return 3; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 2) return;
        const NodeInfo& i = pitchInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) semitones_ = v;
        if (index == 1) cents_ = v;
        if (index == 2) mix_.setTarget(v);
        if (index < 2) applyRatio();
    }

    void prepare() override {
        shifter_.prepare();
        const int latency = shifter_.latencyFrames();
        dryL_.prepare(latency);
        dryR_.prepare(latency);
    }

    void reset() override {
        mix_.reset(mix_.target());
        shifter_.reset();
        dryL_.reset();
        dryR_.reset();
    }

    int latencyFrames() const override { return shifter_.latencyFrames(); }

    int tailFrames() const override {
        // Sisa sinyal di dalam butir atau jendela analisis setelah latensi.
        return std::is_same<Shifter, GranularPitch>::value ? kGranularTail : kStretchTail;
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        // Granular tidak punya latensi. Saat mix sudah nol, sinyal kering
        // bisa diteruskan langsung sambil menjaga riwayat untuk ramp berikutnya.
        if constexpr (std::is_same_v<Shifter, GranularPitch>) {
            if (mix_.target() == 0.0f && !mix_.isRamping()) {
                shifter_.advance(in[0].l, in[0].r, frames);
                for (int i = 0; i < frames; ++i) {
                    out.l[i] = in[0].l[i];
                    out.r[i] = in[0].r[i];
                }
                return;
            }
        }
        shifter_.process(in[0].l, in[0].r, wetL_.data(), wetR_.data(), frames);
        const float latency = static_cast<float>(shifter_.latencyFrames());
        for (int i = 0; i < frames; ++i) {
            // Sinyal kering ditunda sebanyak latensi supaya sejajar dengan wet.
            dryL_.write(in[0].l[i]);
            dryR_.write(in[0].r[i]);
            const float dryL = dryL_.read(latency);
            const float dryR = dryR_.read(latency);
            const float mix = mix_.next();
            out.l[i] = dryL * (1.0f - mix) + wetL_[i] * mix;
            out.r[i] = dryR * (1.0f - mix) + wetR_[i] * mix;
        }
    }

private:
    static constexpr int kGranularTail = 60 * kSampleRate / 1000 + 8;
    static constexpr int kStretchTail = 200 * kSampleRate / 1000;

    void applyRatio() { shifter_.setRatio(std::pow(2.0f, (semitones_ + cents_ / 100.0f) / 12.0f)); }

    float semitones_ = 0.0f, cents_ = 0.0f;
    SmoothedValue mix_;
    Shifter shifter_;
    FracDelay dryL_, dryR_;
    std::array<float, kMaxBlock> wetL_{}, wetR_{};
};

}  // namespace

const NodeInfo& pitchInfo() {
    static const NodeInfo info = makePitchInfo();
    return info;
}

const NodeInfo& pitchHqInfo() { return pitchInfo(); }

std::unique_ptr<Node> makePitch() { return std::make_unique<PitchNode<GranularPitch>>(); }
std::unique_ptr<Node> makePitchHq() { return std::make_unique<PitchNode<StretchPitch>>(); }

}  // namespace engine
