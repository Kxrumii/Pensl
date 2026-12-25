// Node Limiter: brickwall peak limiter lookahead 5 ms, stereo-linked, port dari PeakLimiter di :dsp.
//
// PeakLimiter v1 melihat 240 sampel ke depan tanpa menunda keluaran (ia bekerja pada sinyal utuh). Di mesin
// real-time sampel masa depan baru ada setelah tiba, jadi node ini menunda keluaran 240 frame dan melaporkannya
// sebagai latensi graf. Keluaran node setelah 240 frame pertama sama dengan keluaran v1.
#include <algorithm>
#include <cmath>
#include <cstdint>

#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/db_util.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
enum Param { kCeiling, kRelease, kParamCount };
constexpr int kLookahead = 240;  // 5 ms @ 48 kHz, tetap (R3)
constexpr int kRing = 256;       // pangkat dua >= kLookahead + 1
constexpr int kMask = kRing - 1;
}  // namespace

const NodeInfo& limiterInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kParamCount;
        //          ceilingDb releaseMs
        i.defaults = {-1.0f, 50.0f};
        i.mins = {-24.0f, 5.0f};
        i.maxs = {0.0f, 500.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class LimiterNode : public Node {
public:
    LimiterNode() {
        const NodeInfo& i = limiterInfo();
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(i.defaults[p]);
            current_[p] = i.defaults[p];
        }
        updateCoeffs();
        clearState();
    }

    int paramCount() const override { return kParamCount; }

    void setParam(int index, float v) override {
        if (index < 0 || index >= kParamCount) return;
        const NodeInfo& i = limiterInfo();
        value_[index].setTarget(sanitizeParam(v, i.mins[index], i.maxs[index], i.defaults[index]));
    }

    void prepare() override {}

    void reset() override {
        for (int p = 0; p < kParamCount; ++p) {
            value_[p].reset(value_[p].target());
            current_[p] = value_[p].target();
        }
        updateCoeffs();
        clearState();
    }

    int latencyFrames() const override { return kLookahead; }
    // Tanpa ekor: latensi 240 frame sudah cukup untuk mengeluarkan sampel terakhir masukan, dan gain yang
    // masih meluruh tidak menghasilkan suara setelah masukan berakhir.
    int tailFrames() const override { return 0; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int f = 0; f < frames; ++f) {
            bool changed = false;
            for (int p = 0; p < kParamCount; ++p) {
                if (value_[p].isRamping()) {
                    current_[p] = value_[p].next();
                    changed = true;
                }
            }
            if (changed) updateCoeffs();

            const float il = in[0].l[f];
            const float ir = in[0].r[f];
            // Detektor stereo-linked: kanal yang lebih keras menentukan gain untuk keduanya.
            const double mag = std::max(std::fabs(static_cast<double>(il)), std::fabs(static_cast<double>(ir)));
            const double required = mag > ceilingLin_ ? ceilingLin_ / mag : 1.0;

            const int64_t n = count_;
            const int slot = static_cast<int>(n & kMask);
            inL_[slot] = il;
            inR_[slot] = ir;
            required_[slot] = required;
            ceiling_[slot] = ceilingLin_;

            // Minimum geser (deque monoton) atas jendela [n - kLookahead, n].
            while (tail_ > head_ && required_[dq_[(tail_ - 1) & kMask] & kMask] >= required) --tail_;
            dq_[tail_ & kMask] = n;
            ++tail_;

            const int64_t i = n - kLookahead;
            ++count_;
            if (i < 0) {
                out.l[f] = 0.0f;  // latensi: belum ada sampel yang jendelanya lengkap
                out.r[f] = 0.0f;
                continue;
            }
            while (dq_[head_ & kMask] < i) ++head_;
            const double targetGain = required_[dq_[head_ & kMask] & kMask];

            smoothedGain_ = (targetGain < smoothedGain_)
                                ? attackCoeff_ * smoothedGain_ + (1.0 - attackCoeff_) * targetGain
                                : releaseCoeff_ * smoothedGain_ + (1.0 - releaseCoeff_) * targetGain;

            const int slotI = static_cast<int>(i & kMask);
            const double effective = std::min(smoothedGain_, required_[slotI]);
            const double c = ceiling_[slotI];
            out.l[f] = static_cast<float>(std::min(std::max(static_cast<double>(inL_[slotI]) * effective, -c), c));
            out.r[f] = static_cast<float>(std::min(std::max(static_cast<double>(inR_[slotI]) * effective, -c), c));
        }
    }

private:
    void updateCoeffs() {
        ceilingLin_ = fromDb(current_[kCeiling]);
        attackCoeff_ = std::exp(-2.2 / kLookahead);
        releaseCoeff_ = std::exp(-1.0 / (static_cast<double>(current_[kRelease]) * 0.001 * kSampleRate));
    }

    void clearState() {
        count_ = 0;
        head_ = 0;
        tail_ = 0;
        smoothedGain_ = 1.0;
        for (int i = 0; i < kRing; ++i) {
            inL_[i] = 0.0f;
            inR_[i] = 0.0f;
            required_[i] = 1.0;
            ceiling_[i] = ceilingLin_;
            dq_[i] = 0;
        }
    }

    SmoothedValue value_[kParamCount];
    float current_[kParamCount];
    double ceilingLin_ = 1.0;
    double attackCoeff_ = 0.0;
    double releaseCoeff_ = 0.0;
    double smoothedGain_ = 1.0;

    // Cincin sampel tertunda, gain yang dibutuhkan, dan ceiling per sampel (ceiling bisa berubah di tengah jalan).
    float inL_[kRing];
    float inR_[kRing];
    double required_[kRing];
    double ceiling_[kRing];
    int64_t dq_[kRing];
    int64_t head_ = 0;
    int64_t tail_ = 0;
    int64_t count_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeLimiter() { return std::make_unique<LimiterNode>(); }

}  // namespace engine
