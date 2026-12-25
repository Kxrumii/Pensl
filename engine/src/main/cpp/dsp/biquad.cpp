#include "biquad.h"

#include <algorithm>
#include <cmath>

namespace engine {

namespace {

constexpr double kPi = 3.14159265358979323846;
constexpr double kButterworthQ = 0.7071067811865476;

double cleanFs(double fs) { return (std::isfinite(fs) && fs > 0.0) ? fs : 48000.0; }

double clampFreq(double fs, double f) {
    if (std::isnan(f)) f = 1000.0;
    return std::min(std::max(f, 10.0), 0.45 * fs);
}

double clampQ(double q) {
    if (std::isnan(q)) q = kButterworthQ;
    return std::min(std::max(q, 0.1), 20.0);
}

double clampGain(double gainDb) {
    if (std::isnan(gainDb)) gainDb = 0.0;
    return std::min(std::max(gainDb, -40.0), 40.0);
}

BiquadCoeffs normalized(double b0, double b1, double b2, double a0, double a1, double a2) {
    BiquadCoeffs c;
    c.b0 = b0 / a0;
    c.b1 = b1 / a0;
    c.b2 = b2 / a0;
    c.a1 = a1 / a0;
    c.a2 = a2 / a0;
    return c;
}

}  // namespace

BiquadCoeffs bypassCoeffs() { return BiquadCoeffs{}; }

BiquadCoeffs makeHighPass(double fs, double freqHz, double q) {
    fs = cleanFs(fs);
    const double w0 = 2.0 * kPi * clampFreq(fs, freqHz) / fs;
    const double cosW0 = std::cos(w0);
    const double alpha = std::sin(w0) / (2.0 * clampQ(q));
    return normalized((1.0 + cosW0) * 0.5, -(1.0 + cosW0), (1.0 + cosW0) * 0.5, 1.0 + alpha, -2.0 * cosW0, 1.0 - alpha);
}

BiquadCoeffs makeLowPass(double fs, double freqHz, double q) {
    fs = cleanFs(fs);
    const double w0 = 2.0 * kPi * clampFreq(fs, freqHz) / fs;
    const double cosW0 = std::cos(w0);
    const double alpha = std::sin(w0) / (2.0 * clampQ(q));
    return normalized((1.0 - cosW0) * 0.5, 1.0 - cosW0, (1.0 - cosW0) * 0.5, 1.0 + alpha, -2.0 * cosW0, 1.0 - alpha);
}

BiquadCoeffs makeLowShelf(double fs, double freqHz, double gainDb, double q) {
    fs = cleanFs(fs);
    gainDb = clampGain(gainDb);
    if (gainDb == 0.0) return bypassCoeffs();
    const double a = std::pow(10.0, gainDb / 40.0);
    const double w0 = 2.0 * kPi * clampFreq(fs, freqHz) / fs;
    const double cosW0 = std::cos(w0);
    const double alpha = std::sin(w0) / (2.0 * clampQ(q));
    const double twoSqrtAAlpha = 2.0 * std::sqrt(a) * alpha;
    return normalized(a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha),
                      2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0),
                      a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha),
                      (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha,
                      -2.0 * ((a - 1.0) + (a + 1.0) * cosW0),
                      (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha);
}

BiquadCoeffs makePeaking(double fs, double freqHz, double gainDb, double q) {
    fs = cleanFs(fs);
    gainDb = clampGain(gainDb);
    if (gainDb == 0.0) return bypassCoeffs();
    const double a = std::pow(10.0, gainDb / 40.0);
    const double w0 = 2.0 * kPi * clampFreq(fs, freqHz) / fs;
    const double cosW0 = std::cos(w0);
    const double alpha = std::sin(w0) / (2.0 * clampQ(q));
    return normalized(1.0 + alpha * a, -2.0 * cosW0, 1.0 - alpha * a, 1.0 + alpha / a, -2.0 * cosW0, 1.0 - alpha / a);
}

BiquadCoeffs makeHighShelf(double fs, double freqHz, double gainDb, double q) {
    fs = cleanFs(fs);
    gainDb = clampGain(gainDb);
    if (gainDb == 0.0) return bypassCoeffs();
    const double a = std::pow(10.0, gainDb / 40.0);
    const double w0 = 2.0 * kPi * clampFreq(fs, freqHz) / fs;
    const double cosW0 = std::cos(w0);
    const double alpha = std::sin(w0) / (2.0 * clampQ(q));
    const double twoSqrtAAlpha = 2.0 * std::sqrt(a) * alpha;
    return normalized(a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha),
                      -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0),
                      a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha),
                      (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha,
                      2.0 * ((a - 1.0) - (a + 1.0) * cosW0),
                      (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha);
}

BiquadCoeffs makeBandPass(double fs, double freqHz, double q) {
    fs = cleanFs(fs);
    const double w0 = 2.0 * kPi * clampFreq(fs, freqHz) / fs;
    const double cosW0 = std::cos(w0);
    const double alpha = std::sin(w0) / (2.0 * clampQ(q));
    return normalized(alpha, 0.0, -alpha, 1.0 + alpha, -2.0 * cosW0, 1.0 - alpha);
}

int decayFrames(const BiquadCoeffs& c) {
    constexpr double kMaxFrames = 20.0 * 48000.0;
    const double disc = c.a1 * c.a1 - 4.0 * c.a2;
    const double radius = disc < 0.0 ? std::sqrt(c.a2) : 0.5 * (std::fabs(c.a1) + std::sqrt(disc));
    if (!(radius > 1e-6)) return 0;
    if (radius >= 1.0) return static_cast<int>(kMaxFrames);
    return static_cast<int>(std::min(std::ceil(std::log(1e-4) / std::log(radius)), kMaxFrames));
}

}  // namespace engine
