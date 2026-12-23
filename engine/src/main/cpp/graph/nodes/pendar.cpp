// Node Pendar: chorus dan shimmer reverb dalam satu kartu (Tahap 3c).
// Parameter: drift, width, tail, bright, blend, mix, shimmer, direction, interval, feed.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/pendar_chorus.h"
#include "../../dsp/pendar_reverb.h"
#include "../../dsp/pendar_shimmer.h"
#include "../../dsp/soft_limit.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
constexpr int kParams = 10;
constexpr int kMaxTailSeconds = 20;  // sama dengan batas ekor node lain; ekspor memudarkan 2 detik terakhirnya
// Penguatan jalur shimmer pada shimmer 1 dan tail 8 s; level oktafnya disetel terhadap pengukuran.
constexpr float kShimmerGain = 1.9f;
// Penguatan jalur feed (reverb kembali ke chorus) pada feed 1 dan tail 8 s; disetel supaya RT60-nya sama dengan Purpl.
constexpr float kFeedGain = 0.27f;
}  // namespace

const NodeInfo& pendarInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kParams;
        // drift, width, tail (detik), bright, blend, mix, shimmer, direction, interval, feed
        i.defaults = {0.45f, 0.7f, 8.0f, 0.7f, 0.5f, 0.5f, 0.88f, 0.0f, 2.0f, 0.5f};
        i.mins = {0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
        i.maxs = {1.0f, 1.0f, 20.0f, 1.0f, 1.0f, 1.0f, 1.0f, 2.0f, 2.0f, 1.0f};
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
        if (index == 6) glow_.setTarget(v);
        if (index == 7) direction_ = static_cast<int>(std::lround(v));
        if (index == 8) interval_ = static_cast<int>(std::lround(v));
        if (index == 2 || index == 7 || index == 8) shimmer_.set(direction_, interval_, tail_);
        if (index == 9) feed_.setTarget(v);
    }

    void prepare() override {
        chorus_.prepare();
        reverb_.prepare();
        shimmer_.prepare();
    }

    void reset() override {
        resetParams();
        chorus_.reset();
        reverb_.reset();
        shimmer_.reset();
        sendL_ = sendR_ = roomL_ = roomR_ = 0.0f;
    }

    // Disetel terhadap pengukuran peluruhan sampai -70 dB di berbagai tail, shimmer, dan feed. Feed menambah waktu
    // yang hampir tetap karena penguatannya sudah dikecilkan untuk ekor panjang; di bawah tail 4 detik
    // tambahannya ikut mengecil.
    int tailFrames() const override {
        const float seconds = 1.0f + tail_ * (1.2f + 0.2f * glow_.target()) + 6.0f * feed_.target() * std::min(1.0f, tail_ / 4.0f);
        return static_cast<int>(std::min(seconds, static_cast<float>(kMaxTailSeconds)) * static_cast<float>(kSampleRate));
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            // Makin panjang ekornya, makin besar penguatan reverb, jadi kedua jalur balik dikecilkan. Resonansi
            // tumbuh sebanding dengan tail (feed), energi total sebanding dengan akarnya (shimmer).
            const float loop = std::sqrt(8.0f / tail_);
            // Feed: reverb sampel sebelumnya masuk lagi ke chorus.
            // Dibatasi 1,5: lebih dari itu, di sekitar tail 4 detik putarannya membengkak saat drift 0.
            const float feed = kFeedGain * std::min(8.0f / tail_, 1.5f) * feed_.next();
            float wetL = 0.0f, wetR = 0.0f;
            chorus_.tick(dryL + std::tanh(feed * roomL_), dryR + std::tanh(feed * roomR_), drift_.next(), width_.next(),
                         wetL, wetR);
            // Reverb menerima suara asli, chorus, dan shimmer.
            float roomL = 0.0f, roomR = 0.0f;
            reverb_.tick(dryL + wetL + sendL_, dryR + wetR + sendR_, roomL, roomR);
            shimmer_.tick(dryL, dryR, roomL, roomR, kShimmerGain * loop * glow_.next(), sendL_, sendR_);
            roomL_ = roomL;
            roomR_ = roomR;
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
        glow_.reset(glow_.target());
        feed_.reset(feed_.target());
    }

    float tail_ = 8.0f, bright_ = 0.7f;
    int direction_ = 0, interval_ = 2;
    float sendL_ = 0.0f, sendR_ = 0.0f, roomL_ = 0.0f, roomR_ = 0.0f;
    SmoothedValue drift_, width_, blend_, mix_, glow_, feed_;
    PendarChorus chorus_;
    PendarReverb reverb_;
    PendarShimmer shimmer_;
};

}  // namespace

std::unique_ptr<Node> makePendar() { return std::make_unique<PendarNode>(); }

}  // namespace engine
