// Shimmer untuk node Pendar: keluaran reverb digeser nadanya lalu dikembalikan ke masukan reverb.
// Yang lewat hanya saat suara asli ditahan. Dua suara per arah yang sedikit beda setelan memberi denyut cepat
// khasnya (Riset 09).
#pragma once

#include <algorithm>
#include <array>
#include <cmath>

#include "../core/constants.h"
#include "biquad.h"
#include "granular_pitch.h"
#include "sustain_detector.h"

namespace engine {

class PendarShimmer {
public:
    // Mengalokasikan memori (bukan thread audio).
    void prepare() {
        for (auto& s : up_) s.prepare();
        for (auto& s : down_) s.prepare();
        for (auto& f : dip_) f.set(makePeaking(static_cast<double>(kSampleRate), 2000.0, -4.0, 0.8));
    }

    void reset() {
        for (auto& s : up_) s.reset();
        for (auto& s : down_) s.reset();
        gate_.reset();
        toneL_ = toneR_ = 0.0f;
        for (auto& f : dip_) f.reset();
    }

    // direction 0 naik, 1 turun, 2 keduanya. interval 0 = 5, 1 = 7, 2 = 12 semitone.
    void set(int direction, int interval, float tailS) {
        const int semitones = interval == 0 ? 5 : (interval == 1 ? 7 : 12);
        const float ratio = std::pow(2.0f, static_cast<float>(semitones) / 12.0f);
        // Dua suara per arah yang sedikit beda setelan saling berdenyut sekitar 8 Hz pada oktaf 880 Hz.
        for (size_t v = 0; v < 2; ++v) {
            up_[v].setRatio(ratio * kDetune[v]);
            down_[v].setRatio(kDetune[v] / ratio);
        }
        // Dua arah sekaligus membawa nada naik lalu turun kembali ke frekuensi asal, jadi putarannya bisa membesar
        // sendiri. Yang menentukan hasil kali keduanya, jadi jalur turun yang dikecilkan dan kilau di atasnya tetap.
        // Kuart dan kuint butuh lebih rendah. Di tail sangat panjang jalur turun oktaf dikecilkan lagi.
        const bool octave = interval == 2;
        const float bothUp = octave ? kBothUpOctave : kBothUpInterval;
        const float bothDown = octave ? kBothDownOctave * std::min(1.0f, 12.0f / tailS) : kBothDownInterval;
        const float up = direction == 1 ? 0.0f : (direction == 2 ? bothUp : 1.0f);
        const float down = direction == 0 ? 0.0f : (direction == 2 ? bothDown : kDownGain);
        // Penggeser yang baru dipakai lagi dibersihkan dulu, supaya suara lama tidak ikut terputar.
        if (upGain_ == 0.0f && up > 0.0f)
            for (auto& s : up_) s.reset();
        if (downGain_ == 0.0f && down > 0.0f)
            for (auto& s : down_) s.reset();
        upGain_ = up;
        downGain_ = down;
    }

    // dry = suara asli (untuk gerbang), wet = keluaran reverb sampel ini. Hasilnya dipakai sampel berikutnya.
    void tick(float dryL, float dryR, float wetL, float wetR, float amount, float& sendL, float& sendR) {
        const float held = gate_.tick(dryL, dryR);
        float l = 0.0f, r = 0.0f;
        if (upGain_ > 0.0f) add(up_, upGain_, wetL, wetR, l, r);
        if (downGain_ > 0.0f) add(down_, downGain_, wetL, wetR, l, r);
        // Diredam di tiap putaran, supaya oktaf di atas oktaf tidak menumpuk jadi desis.
        toneL_ += kTone * (l - toneL_);
        toneR_ += kTone * (r - toneR_);
        if (std::fabs(toneL_) < 1e-20f) toneL_ = 0.0f;
        if (std::fabs(toneR_) < 1e-20f) toneR_ = 0.0f;
        l = static_cast<float>(dip_[0].process(l));
        r = static_cast<float>(dip_[1].process(r));
        const float gain = amount * held;
        // Sebagian frekuensi tinggi tetap lewat (shelf), supaya kilaunya tidak mati.
        // Pembatas lunak: umpan balik tidak pernah melewati ±1.
        sendL = std::tanh(gain * (toneL_ + kAir * (l - toneL_)));
        sendR = std::tanh(gain * (toneR_ + kAir * (r - toneR_)));
    }

private:
    static constexpr std::array<float, 2> kDetune = {1.0055f, 0.9965f};

    static void add(std::array<GranularPitch, 2>& voices, float gain, float inL, float inR, float& l, float& r) {
        for (auto& voice : voices) {
            float vl = 0.0f, vr = 0.0f;
            voice.process(&inL, &inR, &vl, &vr, 1);
            l += 0.7071f * gain * vl;
            r += 0.7071f * gain * vr;
        }
    }

    static constexpr int kWindowFrames = 95 * kSampleRate / 1000;
    static constexpr int kHoldFrames = 370 * kSampleRate / 1000;
    static constexpr float kOpen = 0.000208312f;   // 100 ms
    static constexpr float kClose = 0.000104161f;  // 200 ms
    // Nada yang turun tidak ikut teredam di jalur ini, jadi penguatannya lebih kecil.
    static constexpr float kDownGain = 0.6f;
    static constexpr float kBothUpOctave = 0.8f, kBothDownOctave = 0.1f;
    static constexpr float kBothUpInterval = 0.55f, kBothDownInterval = 0.08f;
    static constexpr float kTone = 0.156f;  // satu kutub 1,3 kHz pada 48 kHz
    static constexpr float kAir = 0.4f;     // sisa frekuensi tinggi di atas titik itu

    std::array<GranularPitch, 2> up_ = {GranularPitch(kWindowFrames), GranularPitch(kWindowFrames)};
    std::array<GranularPitch, 2> down_ = {GranularPitch(kWindowFrames), GranularPitch(kWindowFrames)};
    SustainDetector gate_{kHoldFrames, kOpen, kClose};
    float upGain_ = 1.0f, downGain_ = 0.0f;
    float toneL_ = 0.0f, toneR_ = 0.0f;
    std::array<Biquad, 2> dip_;  // meredam sedikit sekitar 2 kHz
};

}  // namespace engine
