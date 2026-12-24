// Node Shimmer: reverb pantulan awal + FDN 8 jalur bermodulasi (Lagrange enam titik) dengan pitch dua suara
// granular berdenyut atau Signalsmith Stretch di jalur umpan balik, gerbang nada ditahan, ducking, dan feed.
// Pada mode dua arah (direction == 2), pita jalur naik (>280 Hz) dan jalur turun (<1200 Hz) dipisah supaya
// sub-oktaf tetap terasa tanpa membuat loop tertutup yang berosilasi.
#include <algorithm>
#include <array>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/biquad.h"
#include "../../dsp/duck.h"
#include "../../dsp/feed_loop.h"
#include "../../dsp/granular_pitch.h"
#include "../../dsp/shimmer_reverb.h"
#include "../../dsp/soft_limit.h"
#include "../../dsp/stretch_pitch.h"
#include "../../dsp/sustain_detector.h"
#include "../../dsp/wet_band.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& shimmerInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 13;
        // size, decayS, damping, amount, direction, mix, algorithm, duck, lowCutHz, highCutHz, interval, holdOnly, feed
        i.defaults = {0.7f, 4.0f, 0.4f, 0.4f, 0.0f, 0.35f, 0.0f, 0.0f, 20.0f, 20000.0f, 2.0f, 0.0f, 0.0f};
        i.mins = {0.0f, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 20.0f, 500.0f, 0.0f, 0.0f, 0.0f};
        i.maxs = {1.0f, 20.0f, 1.0f, 1.0f, 2.0f, 1.0f, 1.0f, 1.0f, 2000.0f, 20000.0f, 2.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr int kParams = 13;
constexpr int kChunk = 64;
constexpr int kWindowFrames = 95 * kSampleRate / 1000;
constexpr int kHoldFrames = 370 * kSampleRate / 1000;
constexpr float kGateOpen = 0.000208312f;   // 100 ms
constexpr float kGateClose = 0.000104161f;  // 200 ms
constexpr int kMaxTailFrames = 20 * kSampleRate;

constexpr std::array<float, 2> kDetune = {1.0055f, 0.9965f};
constexpr float kLoopLowCutHz = 90.0f;
constexpr float kLoopBrightHz = 18000.0f;
constexpr float kLoopDarkHz = 4000.0f;

// Warna jalur balik shimmer: terbuka agar ekor vokal mode Siang terasa lapang dan berkilau.
constexpr float kTone = 0.34f;  // satu kutub ~3,2 kHz pada 48 kHz
constexpr float kAir = 0.90f;
constexpr float kDownSoloGain = 0.72f;
constexpr float kBothUpOctave = 0.95f;
constexpr float kBothDownFeedback = 0.32f;
constexpr float kBothUpOctaveHq = 0.58f;
constexpr float kBothDownFeedbackHq = 0.14f;
constexpr float kBothSubParallel = 0.92f;
constexpr float kBothUpInterval = 0.58f;
constexpr float kBothDownInterval = 0.20f;
constexpr float kBothUpIntervalHq = 0.42f;
constexpr float kBothDownIntervalHq = 0.12f;

class ShimmerNode : public Node {
public:
    ShimmerNode() {
        const NodeInfo& i = shimmerInfo();
        for (int k = 0; k < kParams; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        resetParams();
    }

    int paramCount() const override { return kParams; }

    void setParam(int index, float value) override {
        if (index < 0 || index >= kParams) return;
        const NodeInfo& i = shimmerInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) size_ = v;
        if (index == 1) decay_ = v;
        if (index == 2) {
            damping_ = v;
            loopHighCut_ = kLoopBrightHz * std::pow(kLoopDarkHz / kLoopBrightHz, v);
        }
        if (index == 3) amount_ = v;
        if (index == 4) {
            direction_ = static_cast<int>(std::lround(v));
            updateDirectionGains();
        }
        if (index == 5) mix_.setTarget(v);
        if (index == 6) {
            highQuality_ = v >= 0.5f;
            updateDirectionGains();
            updateFeedback();
        }
        if (index == 7) duck_.setTarget(v);
        if (index == 8) lowCut_.setTarget(v);
        if (index == 9) highCut_.setTarget(v);
        if (index == 10) {
            interval_ = static_cast<int>(std::lround(v));
            updateRatios();
            updateDirectionGains();
        }
        if (index == 11) holdOnly_.setTarget(v);
        if (index == 12) feed_.setTarget(v);
        if (index <= 2) reverb_.set(size_, decay_, damping_);
        if (index <= 3) updateFeedback();
    }

    void prepare() override {
        reverb_.prepare();
        feedLoop_.prepare();
        for (auto& s : upGranular_) s.prepare();
        for (auto& s : downGranular_) s.prepare();
        upStretch_.prepare();
        downStretch_.prepare();
        const double fs = static_cast<double>(kSampleRate);
        for (auto& f : loopDip_) f.set(bypassCoeffs());
        upSplitHpf_.set(makeHighPass(fs, 280.0, 0.7071068));
        downSplitLpf_.set(makeLowPass(fs, 1200.0, 0.7071068));
        for (auto& f : subOutLpf_) f.set(makeLowPass(fs, 1500.0, 0.7071068));
    }

    void reset() override {
        resetParams();
        reverb_.reset();
        for (auto& s : upGranular_) s.reset();
        for (auto& s : downGranular_) s.reset();
        upStretch_.reset();
        downStretch_.reset();
        for (auto& f : loopDip_) f.reset();
        upSplitHpf_.reset();
        downSplitLpf_.reset();
        for (auto& f : subOutLpf_) f.reset();
        band_.reset();
        wetBand_.reset();
        ducker_.reset();
        sustain_.reset();
        feedLoop_.reset();
        feedL_ = feedR_ = toneL_ = toneR_ = 0.0f;
        sendUp_.fill(0.0f);
        sendDown_.fill(0.0f);
        returnL_.fill(0.0f);
        returnR_.fill(0.0f);
        subOutL_.fill(0.0f);
        subOutR_.fill(0.0f);
        pos_ = 0;
        running_.fill(false);
    }

    int tailFrames() const override {
        const float seconds =
            1.0f + decay_ * (1.25f + 0.25f * amount_) + 6.0f * feed_.target() * std::min(1.0f, decay_ / 4.0f);
        return std::min(static_cast<int>(seconds * static_cast<float>(kSampleRate)), kMaxTailFrames);
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            const float feedback = feedback_.next();
            const float feedAmount = feed_.next();
            const float feed = reverb_.feedGain(feedAmount);
            float wetL = 0.0f, wetR = 0.0f;
            reverb_.tick(
                dryL + feedback * returnL_[pos_] + feed * feedL_,
                dryR + feedback * returnR_[pos_] + feed * feedR_,
                wetL,
                wetR);

            if (feedAmount > 0.0f) {
                feedL_ = wetL;
                feedR_ = wetR;
                feedLoop_.tick(feedL_, feedR_);
                feedL_ = std::tanh(feedL_);
                feedR_ = std::tanh(feedR_);
            } else {
                feedLoop_.write(wetL, wetR);
                feedL_ = feedR_ = 0.0f;
            }

            const float hold = holdOnly_.next();
            const float held = sustain_.tick(dryL, dryR);
            const float gate = 1.0f - hold + hold * held;
            const float monoWet = 0.5f * (wetL + wetR) * gate;
            const float bothWeight = both_.next();
            // Pita dipisah hanya ketika kedua arah berjalan bersamaan agar tidak saling memberi umpan balik.
            const float upSplit = static_cast<float>(upSplitHpf_.process(monoWet));
            const float downSplit = static_cast<float>(downSplitLpf_.process(monoWet));
            sendUp_[pos_] = monoWet + bothWeight * (upSplit - monoWet);
            sendDown_[pos_] = monoWet + bothWeight * (downSplit - monoWet);

            const float subL = subOutL_[pos_];
            const float subR = subOutR_[pos_];
            if (++pos_ == kChunk) {
                shiftChunk();
                pos_ = 0;
            }

            const float g = ducker_.gain(dryL, dryR, duck_.next());
            const float mix = mix_.next();
            const float makeup = reverb_.makeup();
            float outWetL = wetL * makeup + subL;
            float outWetR = wetR * makeup + subR;
            const float lowCut = lowCut_.next();
            const float highCut = highCut_.next();
            wetBand_.process(outWetL, outWetR, lowCut, highCut);
            out.l[i] = dryL * (1.0f - mix) + softLimit(outWetL) * g * mix;
            out.r[i] = dryR * (1.0f - mix) + softLimit(outWetR) * g * mix;
        }
    }

private:
    void updateRatios() {
        constexpr int kSemitones[3] = {5, 7, 12};
        const float ratio = std::pow(2.0f, static_cast<float>(kSemitones[interval_]) / 12.0f);
        for (size_t v = 0; v < 2; ++v) {
            upGranular_[v].setRatio(ratio * kDetune[v]);
            downGranular_[v].setRatio(kDetune[v] / ratio);
        }
        upStretch_.setRatio(ratio);
        downStretch_.setRatio(1.0f / ratio);
    }

    void updateDirectionGains() {
        const bool octave = interval_ == 2;
        const float bothUp = highQuality_ ? (octave ? kBothUpOctaveHq : kBothUpIntervalHq)
                                          : (octave ? kBothUpOctave : kBothUpInterval);
        const float bothDown = highQuality_ ? (octave ? kBothDownFeedbackHq : kBothDownIntervalHq)
                                            : (octave ? kBothDownFeedback : kBothDownInterval);
        const float upTarget = direction_ == 1 ? 0.0f : (direction_ == 2 ? bothUp : 1.0f);
        const float downTarget = direction_ == 0 ? 0.0f : (direction_ == 2 ? bothDown : kDownSoloGain);
        const float subTarget = (direction_ == 2 && octave) ? kBothSubParallel : 0.0f;
        up_.setTarget(upTarget);
        down_.setTarget(downTarget);
        subGain_.setTarget(subTarget);
        both_.setTarget(direction_ == 2 ? 1.0f : 0.0f);
    }

    void updateFeedback() {
        // Kalibrasi setara Pendar: ~1.9 pada decay 8 s, mengecil berlawanan akar decay agar ekor panjang tetap stabil.
        // Signalsmith bersifat koheren (tanpa detune ganda), jadi penguatan balik dijaga sedikit lebih konservatif.
        const float decayScale = std::clamp(std::sqrt(8.0f / decay_), 0.55f, 1.35f);
        const float algoScale = highQuality_ ? 0.72f : 1.0f;
        feedback_.setTarget(amount_ * 1.9f * decayScale * algoScale);
    }

    // Dua suara detune dipanning berlawanan secara lembut supaya kilau menyebar lebar tanpa merusak mono.
    template <class Shifter>
    void runDual(std::array<Shifter, 2>& shifters, size_t slot, bool active, const std::array<float, kChunk>& src,
                 std::array<float, kChunk>& outL, std::array<float, kChunk>& outR) {
        if (active) {
            if (!running_[slot])
                for (auto& s : shifters) s.reset();
            std::array<float, kChunk> l{}, r{};
            for (size_t v = 0; v < 2; ++v) {
                shifters[v].process(src.data(), src.data(), l.data(), r.data(), kChunk);
                const float wL = v == 0 ? 0.62f : 0.28f;
                const float wR = v == 0 ? 0.28f : 0.62f;
                for (int i = 0; i < kChunk; ++i) {
                    const float m = 0.5f * (l[i] + r[i]);
                    outL[i] += wL * m;
                    outR[i] += wR * m;
                }
            }
        }
        running_[slot] = active;
    }

    template <class Shifter>
    void runSingle(Shifter& shifter, size_t slot, bool active, const std::array<float, kChunk>& src,
                   std::array<float, kChunk>& outL, std::array<float, kChunk>& outR) {
        if (active) {
            if (!running_[slot]) shifter.reset();
            shifter.process(src.data(), src.data(), outL.data(), outR.data(), kChunk);
        }
        running_[slot] = active;
    }

    void shiftChunk() {
        std::array<float, kChunk> upL{}, upR{}, downL{}, downR{}, upGain, downGain, subGain;
        float upMax = 0.0f, downMax = 0.0f;
        for (int i = 0; i < kChunk; ++i) {
            upGain[i] = up_.next();
            downGain[i] = down_.next();
            subGain[i] = subGain_.next();
            upMax = std::max(upMax, upGain[i]);
            downMax = std::max(downMax, downGain[i]);
        }
        runDual(upGranular_, 0, upMax > 0.0f && !highQuality_, sendUp_, upL, upR);
        runSingle(upStretch_, 1, upMax > 0.0f && highQuality_, sendUp_, upL, upR);
        runDual(downGranular_, 2, downMax > 0.0f && !highQuality_, sendDown_, downL, downR);
        runSingle(downStretch_, 3, downMax > 0.0f && highQuality_, sendDown_, downL, downR);
        const float subAmount = amount_;
        for (int i = 0; i < kChunk; ++i) {
            float l = upL[i] * upGain[i] + downL[i] * downGain[i];
            float r = upR[i] * upGain[i] + downR[i] * downGain[i];
            toneL_ += kTone * (l - toneL_);
            toneR_ += kTone * (r - toneR_);
            if (std::fabs(toneL_) < 1e-20f) toneL_ = 0.0f;
            if (std::fabs(toneR_) < 1e-20f) toneR_ = 0.0f;
            float shapedL = static_cast<float>(loopDip_[0].process(l));
            float shapedR = static_cast<float>(loopDip_[1].process(r));
            band_.process(shapedL, shapedR, kLoopLowCutHz, loopHighCut_);
            returnL_[i] = std::tanh(toneL_ + kAir * (shapedL - toneL_));
            returnR_[i] = std::tanh(toneR_ + kAir * (shapedR - toneR_));
            const float rawSubL = static_cast<float>(subOutLpf_[0].process(downL[i]));
            const float rawSubR = static_cast<float>(subOutLpf_[1].process(downR[i]));
            subOutL_[i] = std::tanh(rawSubL * subGain[i] * subAmount);
            subOutR_[i] = std::tanh(rawSubR * subGain[i] * subAmount);
        }
    }

    void resetParams() {
        feedback_.reset(feedback_.target());
        up_.reset(up_.target());
        down_.reset(down_.target());
        subGain_.reset(subGain_.target());
        both_.reset(both_.target());
        mix_.reset(mix_.target());
        duck_.reset(duck_.target());
        lowCut_.reset(lowCut_.target());
        highCut_.reset(highCut_.target());
        holdOnly_.reset(holdOnly_.target());
        feed_.reset(feed_.target());
    }

    float size_ = 0.7f, decay_ = 4.0f, damping_ = 0.4f, amount_ = 0.4f;
    int direction_ = 0, interval_ = 2;
    bool highQuality_ = false;
    float loopHighCut_ = kLoopBrightHz;
    SmoothedValue feedback_, up_, down_, subGain_, both_, mix_, duck_, lowCut_, highCut_, holdOnly_, feed_;
    float feedL_ = 0.0f, feedR_ = 0.0f, toneL_ = 0.0f, toneR_ = 0.0f;
    FeedLoop feedLoop_;
    ShimmerReverb reverb_;
    std::array<GranularPitch, 2> upGranular_ = {GranularPitch(kWindowFrames), GranularPitch(kWindowFrames)};
    std::array<GranularPitch, 2> downGranular_ = {GranularPitch(kWindowFrames), GranularPitch(kWindowFrames)};
    StretchPitch upStretch_{1}, downStretch_{1};
    std::array<Biquad, 2> loopDip_, subOutLpf_;
    Biquad upSplitHpf_, downSplitLpf_;
    WetBand band_, wetBand_;
    Ducker ducker_;
    SustainDetector sustain_{kHoldFrames, kGateOpen, kGateClose};
    std::array<float, kChunk> sendUp_{}, sendDown_{}, returnL_{}, returnR_{}, subOutL_{}, subOutR_{};
    std::array<bool, 4> running_{};
    int pos_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeShimmer() { return std::make_unique<ShimmerNode>(); }

}  // namespace engine
