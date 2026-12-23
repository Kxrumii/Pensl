// Node Width: mengatur lebar stereo lewat komponen samping (L-R), dengan bass yang bisa dijadikan mono.
#include <algorithm>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/biquad.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& widthInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 2;
        i.defaults = {1.0f, 20.0f};  // width, bassMonoHz (20 = mati)
        i.mins = {0.0f, 20.0f};
        i.maxs = {2.0f, 500.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class WidthNode : public Node {
public:
    WidthNode() {
        width_.reset(1.0f);
        bass_.reset(20.0f);
    }

    int paramCount() const override { return 2; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 1) return;
        const NodeInfo& i = widthInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) width_.setTarget(v);
        if (index == 1) bass_.setTarget(v);
    }

    void prepare() override {}

    void reset() override {
        width_.reset(width_.target());
        bass_.reset(bass_.target());
        filter_.reset();
        hz_ = -1.0f;
    }

    int tailFrames() const override { return kSampleRate / 2; }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float width = width_.next();
            const float bass = bass_.next();
            if (bass != hz_) {
                hz_ = bass;
                filter_.set(makeHighPass(kSampleRate, bass, 0.707));
            }
            const float mid = 0.5f * (in[0].l[i] + in[0].r[i]);
            float side = 0.5f * (in[0].l[i] - in[0].r[i]);
            const float high = static_cast<float>(filter_.process(side));
            // Di dekat 20 Hz pengaruhnya dilebur ke nol supaya mati tanpa klik.
            const float weight = std::min(std::max((bass - 20.0f) / 10.0f, 0.0f), 1.0f);
            side = (side + weight * (high - side)) * width;
            out.l[i] = mid + side;
            out.r[i] = mid - side;
        }
    }

private:
    SmoothedValue width_, bass_;
    Biquad filter_;
    float hz_ = -1.0f;
};

}  // namespace

std::unique_ptr<Node> makeWidth() { return std::make_unique<WidthNode>(); }

}  // namespace engine
