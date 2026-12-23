// Waktu tunda yang berpindah lewat crossfade antara dua titik baca. Menggeser titik baca secara lurus
// berbunyi lonjakan nada; di sini nilai lama dan baru dibaca bersamaan lalu dilebur selama kFadeFrames.
// Perubahan yang datang di tengah crossfade diambil sesudah crossfade itu selesai.
#pragma once

#include "../core/constants.h"

namespace engine {

class XfadeDelay {
public:
    struct Tap {
        float from, to, mix;  // hasil = baca(from) * (1 - mix) + baca(to) * mix
    };

    void reset(float frames) {
        from_ = to_ = target_ = frames;
        step_ = 0;
    }
    void setTarget(float frames) { target_ = frames; }
    float target() const { return target_; }
    // Tidak sedang dan tidak akan crossfade; nilainya tetap current() sampai setTarget berikutnya.
    bool idle() const { return step_ == 0 && target_ == from_; }
    float current() const { return from_; }

    Tap next() {
        if (step_ == 0) {
            if (target_ == from_) return {from_, from_, 0.0f};
            to_ = target_;
        }
        ++step_;
        const Tap tap{from_, to_, static_cast<float>(step_) / kFadeFrames};
        if (step_ == kFadeFrames) {
            from_ = to_;
            step_ = 0;
        }
        return tap;
    }

private:
    static constexpr int kFadeFrames = kSampleRate / 25;  // 40 ms

    float from_ = 0.0f, to_ = 0.0f, target_ = 0.0f;
    int step_ = 0;
};

}  // namespace engine
