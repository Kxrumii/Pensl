// Biquad orde dua (Direct Form II Transposed, state double) dan pembuat koefisien RBJ cookbook.
// Rumusnya sama dengan BiquadFilter di :dsp. Bedanya, masukan di luar rentang tidak melempar galat: frekuensi
// dijepit ke [10, 0,45 * fs], Q ke [0,1; 20], gain shelf dan peaking ke +-40 dB, dan NaN diganti nilai netral,
// sehingga parameter dari UI atau preset tidak pernah menghasilkan filter tak stabil atau NaN.
#pragma once

namespace engine {

// Koefisien sudah dinormalisasi dengan a0.
struct BiquadCoeffs {
    double b0 = 1.0;
    double b1 = 0.0;
    double b2 = 0.0;
    double a1 = 0.0;
    double a2 = 0.0;
};

BiquadCoeffs bypassCoeffs();
BiquadCoeffs makeHighPass(double fs, double freqHz, double q);
BiquadCoeffs makeLowPass(double fs, double freqHz, double q);
BiquadCoeffs makeLowShelf(double fs, double freqHz, double gainDb, double q);
BiquadCoeffs makePeaking(double fs, double freqHz, double gainDb, double q);
BiquadCoeffs makeHighShelf(double fs, double freqHz, double gainDb, double q);
BiquadCoeffs makeBandPass(double fs, double freqHz, double q);

// Jumlah sampel sampai respons filter turun 80 dB, dari jari-jari pole terbesar. 0 untuk filter tanpa pole.
int decayFrames(const BiquadCoeffs& c);

class Biquad {
public:
    // Mengganti koefisien tanpa menyentuh state: perubahan halus saat parameter digeser.
    void set(const BiquadCoeffs& c) { c_ = c; }
    const BiquadCoeffs& coeffs() const { return c_; }

    double process(double x) {
        const double y = c_.b0 * x + z1_;
        z1_ = c_.b1 * x - c_.a1 * y + z2_;
        z2_ = c_.b2 * x - c_.a2 * y;
        return y;
    }

    void reset() {
        z1_ = 0.0;
        z2_ = 0.0;
    }

private:
    BiquadCoeffs c_;
    double z1_ = 0.0;
    double z2_ = 0.0;
};

}  // namespace engine
