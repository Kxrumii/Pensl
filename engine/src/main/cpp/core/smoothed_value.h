// Nilai parameter yang dihaluskan per sampel (ramp linear) supaya perubahan tidak berbunyi klik.
// Tidak thread-safe: dipakai di satu thread (thread audio).
#pragma once

#include "constants.h"

namespace engine {

class SmoothedValue {
public:
    void reset(float v) {
        current_ = v;
        target_ = v;
        step_ = 0.0f;
        remaining_ = 0;
    }

    // Mulai ramp dari nilai saat ini ke `v` selama `rampFrames` sampel. rampFrames <= 0: lompat.
    void setTarget(float v, int rampFrames = kParamRampFrames) {
        target_ = v;
        if (rampFrames <= 0 || v == current_) {
            current_ = v;
            step_ = 0.0f;
            remaining_ = 0;
            return;
        }
        remaining_ = rampFrames;
        step_ = (v - current_) / static_cast<float>(rampFrames);
    }

    float next() {
        if (remaining_ > 0) {
            --remaining_;
            // Dihitung mundur dari target, bukan dijumlahkan terus: pembulatan tidak menumpuk pada ramp panjang,
            // jadi sampel terakhir tidak melompat.
            current_ = target_ - step_ * static_cast<float>(remaining_);
        }
        return current_;
    }

    bool isRamping() const { return remaining_ > 0; }
    float target() const { return target_; }

private:
    float current_ = 0.0f;
    float target_ = 0.0f;
    float step_ = 0.0f;
    int remaining_ = 0;
};

}  // namespace engine
