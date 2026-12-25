#include "stretch_pitch.h"

#include "../core/constants.h"
#include "signalsmith-stretch.h"

namespace engine {
namespace {
constexpr long kSeed = 20261223;  // tetap, supaya pratinjau sama dengan ekspor
}

struct StretchPitch::Impl {
    signalsmith::stretch::SignalsmithStretch<float> stretch{kSeed};
    float applied = 0.0f;
};

StretchPitch::StretchPitch(int channels) : channels_(channels) { ratio_.reset(1.0f); }
StretchPitch::~StretchPitch() = default;

void StretchPitch::prepare() {
    impl_ = std::make_unique<Impl>();
    impl_->stretch.presetCheaper(channels_, static_cast<float>(kSampleRate));
    reset();
}

void StretchPitch::reset() {
    ratio_.reset(ratio_.target());
    for (auto& c : in_) c.fill(0.0f);
    for (auto& c : out_) c.fill(0.0f);
    pos_ = 0;
    if (!impl_) return;
    impl_->stretch.reset();
    impl_->applied = ratio_.target();
    impl_->stretch.setTransposeFactor(impl_->applied);
}

void StretchPitch::setRatio(float ratio) {
    if (ratio != ratio_.target()) ratio_.setTarget(ratio);
}

int StretchPitch::latencyFrames() const {
    return impl_ ? impl_->stretch.inputLatency() + impl_->stretch.outputLatency() + kChunk : 0;
}

void StretchPitch::process(const float* inL, const float* inR, float* outL, float* outR, int frames) {
    for (int i = 0; i < frames; ++i) {
        const float ratio = ratio_.next();
        in_[0][pos_] = inL[i];
        in_[1][pos_] = inR[i];
        outL[i] = out_[0][pos_];
        outR[i] = out_[channels_ - 1][pos_];
        if (++pos_ < kChunk) continue;
        pos_ = 0;
        if (ratio != impl_->applied) {
            impl_->applied = ratio;
            impl_->stretch.setTransposeFactor(ratio);
        }
        float* input[2] = {in_[0].data(), in_[1].data()};
        float* output[2] = {out_[0].data(), out_[1].data()};
        impl_->stretch.process(input, kChunk, output, kChunk);
    }
}

}  // namespace engine
