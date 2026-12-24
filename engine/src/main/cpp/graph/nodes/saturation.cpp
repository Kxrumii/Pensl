// Node Saturation: drive ke pembentuk gelombang (lembut, overdrive asimetris, atau fuzz), peredam nada (one-pole),
// lalu mix dan level keluaran. Bentuk asimetris menghasilkan DC, jadi bagian itu dilewatkan high-pass 10 Hz.
// Pergantian jenis diramp.
#include <algorithm>
#include <cmath>

#include "../../core/constants.h"
#include "../../core/param_util.h"
#include "../../core/smoothed_value.h"
#include "../../dsp/shaper.h"
#include "builtin_nodes.h"

namespace engine {

const NodeInfo& saturationInfo() {
    static const NodeInfo info = [] {
        NodeInfo i;
        i.paramCount = 5;
        i.defaults = {6.0f, 12000.0f, 0.0f, 1.0f, 0.0f};  // driveDb, toneHz, outputDb, mix, type
        i.mins = {0.0f, 1000.0f, -24.0f, 0.0f, 0.0f};
        i.maxs = {36.0f, 20000.0f, 12.0f, 1.0f, 2.0f};
        i.maxInputs = 1;
        return i;
    }();
    return info;
}

namespace {

class SaturationNode : public Node {
public:
    SaturationNode() {
        const NodeInfo& i = saturationInfo();
        for (int k = 0; k < 5; ++k) setParam(k, i.defaults[static_cast<size_t>(k)]);
        reset();
    }

    int paramCount() const override { return 5; }

    void setParam(int index, float value) override {
        if (index < 0 || index > 4) return;
        const NodeInfo& i = saturationInfo();
        const size_t k = static_cast<size_t>(index);
        const float v = sanitizeParam(value, i.mins[k], i.maxs[k], i.defaults[k]);
        if (index == 0) drive_.setTarget(std::pow(10.0f, v / 20.0f));
        if (index == 1) tone_.setTarget(1.0f - std::exp(-6.2831853f * v / static_cast<float>(kSampleRate)));
        if (index == 2) output_.setTarget(std::pow(10.0f, v / 20.0f));
        if (index == 3) mix_.setTarget(v);
        if (index == 4) {
            const int type = static_cast<int>(std::lround(v));
            soft_.setTarget(type == 0 ? 1.0f : 0.0f);
            overdrive_.setTarget(type == 1 ? 1.0f : 0.0f);
            fuzz_.setTarget(type == 2 ? 1.0f : 0.0f);
        }
    }

    void prepare() override {}

    void reset() override {
        drive_.reset(drive_.target());
        tone_.reset(tone_.target());
        output_.reset(output_.target());
        mix_.reset(mix_.target());
        soft_.reset(soft_.target());
        overdrive_.reset(overdrive_.target());
        fuzz_.reset(fuzz_.target());
        lastDrive_ = -1.0f;
        makeup_ = 1.0f;
        lpL_ = lpR_ = dcL_ = dcR_ = 0.0f;
    }

    // Bentuk asimetris meninggalkan DC yang dibuang high-pass 10 Hz; 150 ms cukup sampai -80 dB.
    int tailFrames() const override {
        return overdrive_.target() + fuzz_.target() > 0.0f ? kSampleRate * 3 / 20 : 0;
    }

    void process(const StereoIn* in, int, StereoOut out, int frames) override {
        for (int i = 0; i < frames; ++i) {
            const float drive = drive_.next();
            const float a = tone_.next();
            const float gain = output_.next();
            const float mix = mix_.next();
            // Kompensasi level: akar drive, supaya kenop drive tidak sekadar menaikkan volume.
            if (drive != lastDrive_) {
                lastDrive_ = drive;
                makeup_ = 1.0f / std::sqrt(drive);
            }
            const float makeup = makeup_;
            const float dryL = in[0].l[i];
            const float dryR = in[0].r[i];
            const float soft = soft_.next();
            const float overdrive = overdrive_.next();
            const float fuzz = fuzz_.next();
            lpL_ += a * (shape(drive * dryL, soft, overdrive, fuzz, dcL_) * makeup - lpL_);
            lpR_ += a * (shape(drive * dryR, soft, overdrive, fuzz, dcR_) * makeup - lpR_);
            if (std::fabs(lpL_) < 1e-20f) lpL_ = 0.0f;
            if (std::fabs(lpR_) < 1e-20f) lpR_ = 0.0f;
            out.l[i] = (dryL * (1.0f - mix) + lpL_ * mix) * gain;
            out.r[i] = (dryR * (1.0f - mix) + lpR_ * mix) * gain;
        }
    }

private:
    static float shape(float x, float soft, float overdrive, float fuzz, float& dc) {
        float uneven = 0.0f;
        if (overdrive != 0.0f) uneven += overdrive * (fastTanh(x + 0.5f) - fastTanh(0.5f));
        // 0,3: kekerasan setara jenis lembut pada rekaman normal; suara pelan tetap naik karena sifat fuzz.
        if (fuzz != 0.0f) uneven += fuzz * 0.3f * std::min(std::max(8.0f * x, -0.8f), 1.0f);
        // High-pass 10 Hz hanya untuk bentuk asimetris, supaya jenis lembut tetap persis seperti semula.
        dc += 0.0013081f * (uneven - dc);
        if (std::fabs(dc) < 1e-20f) dc = 0.0f;
        return soft * fastTanh(x) + (uneven - dc);
    }

    SmoothedValue drive_, tone_, output_, mix_, soft_, overdrive_, fuzz_;
    float lastDrive_ = -1.0f, makeup_ = 1.0f;
    float lpL_ = 0.0f, lpR_ = 0.0f, dcL_ = 0.0f, dcR_ = 0.0f;
};

}  // namespace

std::unique_ptr<Node> makeSaturation() { return std::make_unique<SaturationNode>(); }

}  // namespace engine
