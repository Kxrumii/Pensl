// Garis tunda dengan pembacaan fraksional (interpolasi linear). read(0) = sampel yang terakhir ditulis.
#pragma once

#include <algorithm>
#include <vector>

namespace engine {

class FracDelay {
public:
    // Mengalokasikan memori (bukan thread audio).
    void prepare(int maxFrames) {
        max_ = maxFrames;
        buf_.assign(static_cast<size_t>(maxFrames) + 2, 0.0f);
        write_ = 0;
    }

    void reset() {
        std::fill(buf_.begin(), buf_.end(), 0.0f);
        write_ = 0;
    }

    void write(float x) {
        write_ = (write_ + 1 == static_cast<int>(buf_.size())) ? 0 : write_ + 1;
        buf_[static_cast<size_t>(write_)] = x;
    }

    float read(float delayFrames) const {
        const float d = std::min(std::max(delayFrames, 0.0f), static_cast<float>(max_));
        const int whole = static_cast<int>(d);
        const float frac = d - static_cast<float>(whole);
        const int size = static_cast<int>(buf_.size());
        int a = write_ - whole;
        if (a < 0) a += size;
        const int b = (a == 0) ? size - 1 : a - 1;
        return buf_[static_cast<size_t>(a)] * (1.0f - frac) + buf_[static_cast<size_t>(b)] * frac;
    }

    // Tunda bilangan bulat (0..maxFrames) tanpa interpolasi.
    float readWhole(int delayFrames) const { return at(delayFrames); }

    // Interpolasi kubik (Catmull-Rom): nada tinggi tidak ikut teredam seperti pada interpolasi linear.
    float readCubic(float delayFrames) const {
        const float d = std::min(std::max(delayFrames, 1.0f), static_cast<float>(max_ - 2));
        const int whole = static_cast<int>(d);
        const float t = d - static_cast<float>(whole);
        const float a = at(whole - 1);
        // Tiga sampel berikutnya berurutan mundur di buffer, jadi cukup satu kali cek lilitan.
        int i = write_ - whole;
        if (i < 0) i += static_cast<int>(buf_.size());
        float b, c, e;
        if (i >= 2) {
            const float* p = buf_.data() + i;
            b = p[0];
            c = p[-1];
            e = p[-2];
        } else {
            b = at(whole);
            c = at(whole + 1);
            e = at(whole + 2);
        }
        return b + 0.5f * t * (c - a + t * (2.0f * a - 5.0f * b + 4.0f * c - e + t * (3.0f * (b - c) + e - a)));
    }

    // Interpolasi Lagrange enam titik: redaman nada tinggi jauh lebih kecil daripada kubik. Untuk jalur reverb
    // bermodulasi, tempat sinyal yang sama dibaca berulang-ulang.
    float readSixPoint(float delayFrames) const {
        const float d = std::min(std::max(delayFrames, 2.0f), static_cast<float>(max_ - 3));
        const int whole = static_cast<int>(d);
        const float t = d - static_cast<float>(whole);
        const float p2 = t + 2.0f, p1 = t + 1.0f, m1 = t - 1.0f, m2 = t - 2.0f, m3 = t - 3.0f;
        const float left = p2 * p1, right = m2 * m3;
        const int size = static_cast<int>(buf_.size());
        int i = write_ - whole;
        if (i < 0) i += size;
        float s0, s1, s2, s3, s4, s5;
        if (i >= 3 && i + 2 < size) {
            const float* p = buf_.data() + i;
            s0 = p[2];
            s1 = p[1];
            s2 = p[0];
            s3 = p[-1];
            s4 = p[-2];
            s5 = p[-3];
        } else {
            s0 = at(whole - 2);
            s1 = at(whole - 1);
            s2 = at(whole);
            s3 = at(whole + 1);
            s4 = at(whole + 2);
            s5 = at(whole + 3);
        }
        constexpr float kInv120 = 1.0f / 120.0f;
        return (-p1 * t * m1 * right * s0 +
                5.0f * p2 * t * m1 * right * s1 -
                10.0f * left * m1 * right * s2 +
                10.0f * left * t * right * s3 -
                5.0f * left * t * m1 * m3 * s4 +
                left * t * m1 * m2 * s5) *
               kInv120;
    }

private:
    float at(int delay) const {
        int i = write_ - delay;
        if (i < 0) i += static_cast<int>(buf_.size());
        return buf_[static_cast<size_t>(i)];
    }

    std::vector<float> buf_;
    int write_ = 0;
    int max_ = 0;
};

}  // namespace engine
