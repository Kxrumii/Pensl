// Node Shimmer: reverb FDN dengan pitch naik atau turun (5, 7, atau 12 semitone) di jalur umpan baliknya.
// Pitch diproses per blok internal tetap, jadi umpan balik tertunda satu blok dan hasilnya sama di semua
// ukuran blok pemanggil. Sinyal kering tidak lewat pitch, jadi node ini tanpa latensi.
#include <algorithm>
#include <array>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/duck.h"
#include "../../dsp/fdn_reverb.h"
#include "../../dsp/feed_loop.h"
#include "../../dsp/soft_limit.h"
#include "../../dsp/granular_pitch.h"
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
        i.maxs = {1.0f, 12.0f, 1.0f, 1.0f, 2.0f, 1.0f, 1.0f, 1.0f, 2000.0f, 20000.0f, 2.0f, 1.0f, 1.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr int kParams = 13;
constexpr int kChunk = 64;
constexpr int kMaxTailFrames = 20 * kSampleRate;
// Penguatan umpan balik pada amount penuh. Dikalikan sqrt(1 - g^2), sehingga penguatan daya satu putaran
// loop tetap di bawah 1 pada decay berapa pun.
constexpr float kLoopGain = 3.0f;
// Rentang frekuensi di jalur umpan balik: nada yang naik terus teredam, nada yang turun tidak menumpuk di bas.
constexpr float kLoopLowCutHz = 90.0f;
// Batas atas di loop mengikuti damping: terang pada 0, gelap pada 1.
constexpr float kLoopBrightHz = 18000.0f;
constexpr float kLoopDarkHz = 4000.0f;
// Gain tiap arah saat keduanya aktif. Nada yang naik lalu turun kembali ke frekuensi asalnya, sehingga puncak
// resonansi FDN bisa membuat gain satu putaran melewati 1. Pada 0,55 ekornya tumbuh sendiri di sebagian
// nilai size; 0,33 meluruh di seluruh rentang yang diuji.
constexpr float kBothGain = 0.33f;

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
        if (index == 2) damping_ = v;
        if (index == 3) amount_ = v;
        if (index == 4) {
            const int direction = static_cast<int>(std::lround(v));
            up_.setTarget(direction == 1 ? 0.0f : (direction == 2 ? kBothGain : 1.0f));
            down_.setTarget(direction == 0 ? 0.0f : (direction == 2 ? kBothGain : 1.0f));
        }
        if (index == 5) mix_.setTarget(v);
        if (index == 6) highQuality_ = v >= 0.5f;
        if (index == 7) duck_.setTarget(v);
        if (index == 8) lowCut_.setTarget(v);
        if (index == 9) highCut_.setTarget(v);
        if (index == 10) {
            constexpr int kSemitones[3] = {5, 7, 12};
            const float ratio = std::pow(2.0f, static_cast<float>(kSemitones[std::lround(v)]) / 12.0f);
            upGranular_.setRatio(ratio);
            downGranular_.setRatio(1.0f / ratio);
            upStretch_.setRatio(ratio);
            downStretch_.setRatio(1.0f / ratio);
        }
        if (index == 11) holdOnly_.setTarget(v);
        if (index == 12) feed_.setTarget(v);
        if (index == 2) loopHighCut_ = kLoopBrightHz * std::pow(kLoopDarkHz / kLoopBrightHz, v);
        if (index <= 2) reverb_.set(size_, decay_, damping_);
        if (index <= 3) updateFeedback();
    }

    void prepare() override {
        reverb_.prepare();
        feedLoop_.prepare();
        upGranular_.prepare();
        downGranular_.prepare();
        upStretch_.prepare();
        downStretch_.prepare();
    }

    void reset() override {
        resetParams();
        reverb_.reset();
        upGranular_.reset();
        downGranular_.reset();
        upStretch_.reset();
        downStretch_.reset();
        band_.reset();
        wetBand_.reset();
        ducker_.reset();
        sustain_.reset();
        feedLoop_.reset();
        feedL_ = feedR_ = 0.0f;
        send_.fill(0.0f);
        returnL_.fill(0.0f);
        returnR_.fill(0.0f);
        pos_ = 0;
        running_.fill(false);
    }

    int tailFrames() const override {
        // Umpan balik memanjangkan ekor reverb.
        const float total = 1.5f * decay_ * (1.0f + amount_ + feed_.target()) * static_cast<float>(kSampleRate) + kSampleRate / 2;
        return std::min(static_cast<int>(total), kMaxTailFrames);
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            const float feedback = feedback_.next();
            float wetL = 0.0f, wetR = 0.0f;
            const float amount = feed_.next();
            const float feed = reverb_.feedGain(amount);
            reverb_.tick(dryL + feedback * returnL_[pos_] + feed * feedL_, dryR + feedback * returnR_[pos_] + feed * feedR_,
                         wetL, wetR);
            if (amount > 0.0f) {
                feedL_ = wetL;
                feedR_ = wetR;
                feedLoop_.tick(feedL_, feedR_);
                feedL_ = std::tanh(feedL_);
                feedR_ = std::tanh(feedR_);
            } else {
                feedLoop_.write(wetL, wetR);
                feedL_ = feedR_ = 0.0f;
            }
            // holdOnly: yang dikirim ke pitch hanya bagian yang ditahan.
            const float hold = holdOnly_.next();
            const float held = sustain_.tick(dryL, dryR);
            send_[pos_] = 0.5f * (wetL + wetR) * (1.0f - hold + hold * held);
            if (++pos_ == kChunk) {
                shiftChunk();
                pos_ = 0;
            }
            const float g = ducker_.gain(dryL, dryR, duck_.next());
            const float mix = mix_.next();
            const float makeup = reverb_.makeup();
            const float lowCut = lowCut_.next();
            const float highCut = highCut_.next();
            wetBand_.process(wetL, wetR, lowCut, highCut);
            out.l[i] = dryL * (1.0f - mix) + softLimit(wetL * makeup) * g * mix;
            out.r[i] = dryR * (1.0f - mix) + softLimit(wetR * makeup) * g * mix;
        }
    }

private:
    void updateFeedback() {
        // g = gain satu putaran FDN pada panjang jalur rata-rata (2128 sampel kali skala size).
        const float length = 2128.0f * (0.3f + 1.4f * size_);
        const float g = std::pow(10.0f, -3.0f * length / (decay_ * static_cast<float>(kSampleRate)));
        feedback_.setTarget(amount_ * kLoopGain * std::sqrt(1.0f - g * g));
    }

    void shiftChunk() {
        std::array<float, kChunk> upL{}, upR{}, downL{}, downR{};
        // Ramp arah dimajukan sekali per blok internal.
        float up = 0.0f, down = 0.0f;
        std::array<float, kChunk> upGain, downGain;
        for (int i = 0; i < kChunk; ++i) {
            upGain[i] = up_.next();
            downGain[i] = down_.next();
            up = std::max(up, upGain[i]);
            down = std::max(down, downGain[i]);
        }
        runShifter(upGranular_, 0, up > 0.0f && !highQuality_, upL, upR);
        runShifter(upStretch_, 1, up > 0.0f && highQuality_, upL, upR);
        runShifter(downGranular_, 2, down > 0.0f && !highQuality_, downL, downR);
        runShifter(downStretch_, 3, down > 0.0f && highQuality_, downL, downR);
        for (int i = 0; i < kChunk; ++i) {
            float l = upL[i] * upGain[i] + downL[i] * downGain[i];
            float r = l;
            band_.process(l, r, kLoopLowCutHz, loopHighCut_);
            // Pembatas lunak sebagai pengaman terakhir: umpan balik tidak pernah melewati ±1.
            returnL_[i] = std::tanh(l);
            returnR_[i] = returnL_[i];
        }
    }

    // Shifter yang tidak dipakai tidak diproses, jadi isi buffernya membeku. Saat dipakai lagi ia
    // dibersihkan dulu supaya suara lama tidak keluar (reset tidak mengalokasikan memori).
    template <class Shifter>
    void runShifter(Shifter& shifter, size_t slot, bool active, std::array<float, kChunk>& outL,
                    std::array<float, kChunk>& outR) {
        if (active) {
            if (!running_[slot]) shifter.reset();
            shifter.process(send_.data(), send_.data(), outL.data(), outR.data(), kChunk);
        }
        running_[slot] = active;
    }

    void resetParams() {
        feedback_.reset(feedback_.target());
        up_.reset(up_.target());
        down_.reset(down_.target());
        mix_.reset(mix_.target());
        duck_.reset(duck_.target());
        lowCut_.reset(lowCut_.target());
        highCut_.reset(highCut_.target());
        holdOnly_.reset(holdOnly_.target());
        feed_.reset(feed_.target());
    }

    float size_ = 0.7f, decay_ = 4.0f, damping_ = 0.4f, amount_ = 0.4f;
    bool highQuality_ = false;
    float loopHighCut_ = kLoopBrightHz;
    SmoothedValue feedback_, up_, down_, mix_, duck_, lowCut_, highCut_, holdOnly_, feed_;
    float feedL_ = 0.0f, feedR_ = 0.0f;
    FeedLoop feedLoop_;
    FdnReverb reverb_;
    GranularPitch upGranular_, downGranular_;
    StretchPitch upStretch_{1}, downStretch_{1};
    WetBand band_, wetBand_;
    Ducker ducker_;
    SustainDetector sustain_;
    std::array<float, kChunk> send_{}, returnL_{}, returnR_{};
    std::array<bool, 4> running_{};
    int pos_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeShimmer() { return std::make_unique<ShimmerNode>(); }

}  // namespace engine
