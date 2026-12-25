// Node EQ5: low shelf, tiga peaking, dan high shelf yang semuanya parametrik.
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/biquad.h"
#include "builtin_nodes.h"

namespace engine {

namespace {
// lowFreq, lowGainDb, lalu (freq, gainDb, q) untuk tiga peak, lalu highFreq, highGainDb.
constexpr int kEq5Params = 13;
constexpr int kBands = 5;
}

const NodeInfo& eq5Info() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = kEq5Params;
        i.defaults = {100.0f, 0.0f, 300.0f, 0.0f, 1.0f, 1000.0f, 0.0f, 1.0f, 3500.0f, 0.0f, 1.0f, 8000.0f, 0.0f};
        i.mins = {20.0f, -18.0f, 20.0f, -18.0f, 0.2f, 20.0f, -18.0f, 0.2f, 20.0f, -18.0f, 0.2f, 20.0f, -18.0f};
        i.maxs = {20000.0f, 18.0f, 20000.0f, 18.0f, 8.0f, 20000.0f, 18.0f, 8.0f, 20000.0f, 18.0f, 8.0f, 20000.0f, 18.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

constexpr double kShelfQ = 0.7071067811865476;
constexpr int kCoeffInterval = 32;

// Gain tepat 0 dB membuat pembuat koefisien memakai bypass; sisa keadaan filter lalu keluar sebagai klik.
double audible(float gainDb) { return gainDb == 0.0f ? 1e-9 : static_cast<double>(gainDb); }

class Eq5Node : public Node {
public:
    Eq5Node() {
        const NodeInfo& i = eq5Info();
        for (int p = 0; p < kEq5Params; ++p) {
            value_[p].reset(i.defaults[static_cast<size_t>(p)]);
            current_[p] = i.defaults[static_cast<size_t>(p)];
        }
        updateCoeffs();
    }

    int paramCount() const override { return kEq5Params; }

    void setParam(int index, float v) override {
        if (index < 0 || index >= kEq5Params) return;
        const NodeInfo& i = eq5Info();
        const size_t k = static_cast<size_t>(index);
        value_[index].setTarget(sanitizeParam(v, i.mins[k], i.maxs[k], i.defaults[k]));
    }

    void prepare() override {}

    void reset() override {
        for (int p = 0; p < kEq5Params; ++p) {
            value_[p].reset(value_[p].target());
            current_[p] = value_[p].target();
        }
        updateCoeffs();
        sinceUpdate_ = 0;
        for (auto& channel : filters_)
            for (auto& f : channel) f.reset();
    }

    int tailFrames() const override { return kSampleRate; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            bool ramping = false;
            for (int p = 0; p < kEq5Params; ++p) {
                if (value_[p].isRamping()) {
                    current_[p] = value_[p].next();
                    ramping = true;
                }
            }
            if (ramping) {
                bool stillRamping = false;
                for (int p = 0; p < kEq5Params; ++p) stillRamping = stillRamping || value_[p].isRamping();
                if (++sinceUpdate_ >= kCoeffInterval || !stillRamping) {
                    sinceUpdate_ = 0;
                    updateCoeffs();
                }
            }
            double l = in[0].l[i];
            double r = in[0].r[i];
            for (int b = 0; b < kBands; ++b) {
                l = filters_[0][b].process(l);
                r = filters_[1][b].process(r);
            }
            out.l[i] = static_cast<float>(l);
            out.r[i] = static_cast<float>(r);
        }
    }

private:
    void updateCoeffs() {
        BiquadCoeffs c[kBands];
        c[0] = makeLowShelf(kSampleRate, current_[0], audible(current_[1]), kShelfQ);
        for (int b = 0; b < 3; ++b) {
            const float* p = current_ + 2 + 3 * b;
            c[1 + b] = makePeaking(kSampleRate, p[0], audible(p[1]), p[2]);
        }
        c[4] = makeHighShelf(kSampleRate, current_[11], audible(current_[12]), kShelfQ);
        for (auto& channel : filters_)
            for (int b = 0; b < kBands; ++b) channel[b].set(c[b]);
    }

    SmoothedValue value_[kEq5Params];
    float current_[kEq5Params];
    Biquad filters_[2][kBands];
    int sinceUpdate_ = 0;
};

}  // namespace

std::unique_ptr<Node> makeEq5() { return std::make_unique<Eq5Node>(); }

}  // namespace engine
