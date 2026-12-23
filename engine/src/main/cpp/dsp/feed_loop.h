// Jalur balik bertunda termodulasi: ekor reverb diumpankan lagi ke masukannya dengan sedikit goyangan,
// seperti chorus di dalam loop. Pemanggil yang mengatur penguatannya.
#pragma once

#include "frac_delay.h"
#include "lfo.h"

namespace engine {

class FeedLoop {
public:
    // Mengalokasikan memori (bukan thread audio).
    void prepare() {
        lineL_.prepare(kMaxFrames);
        lineR_.prepare(kMaxFrames);
        reset();
    }

    void reset() {
        lineL_.reset();
        lineR_.reset();
        lfo_.setRate(0.4f);
        lfo_.reset(0.0f);
    }

    // Masukan: wet sampel ini. Keluaran: wet yang sudah tertunda dan bergoyang.
    void tick(float& l, float& r) {
        lineL_.write(l);
        lineR_.write(r);
        const float swing = kDepthFrames * lfo_.next();
        l = lineL_.read(kBaseFrames + swing);
        r = lineR_.read(kBaseFrames - swing);
    }

    // Saat jalur balik mati: hanya mengisi garis tunda dan memajukan goyangan.
    void write(float l, float r) {
        lineL_.write(l);
        lineR_.write(r);
        lfo_.next();
    }

private:
    static constexpr float kBaseFrames = 960.0f;   // 20 ms
    static constexpr float kDepthFrames = 192.0f;  // ±4 ms
    static constexpr int kMaxFrames = 1200;

    FracDelay lineL_, lineR_;
    Lfo lfo_;
};

}  // namespace engine
