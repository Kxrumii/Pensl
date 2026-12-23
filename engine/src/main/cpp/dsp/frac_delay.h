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
        return cubic(t, a, b, c, e);
    }

    // readCubic untuk dua garis berukuran sama yang selalu ditulis bersamaan (kiri dan kanan): indeks cukup
    // dihitung sekali. Hasilnya sama persis dengan dua kali readCubic.
    static void readCubicPair(const FracDelay& l, const FracDelay& r, float delayFrames, float& outL, float& outR) {
        const float d = std::min(std::max(delayFrames, 1.0f), static_cast<float>(l.max_ - 2));
        const int whole = static_cast<int>(d);
        const float t = d - static_cast<float>(whole);
        int i = l.write_ - whole;
        if (i < 0) i += static_cast<int>(l.buf_.size());
        // whole - 1 ada satu langkah di depan i, tiga sampel lain di belakangnya.
        if (i >= 2 && i + 1 < static_cast<int>(l.buf_.size())) {
            const float* p = l.buf_.data() + i;
            const float* q = r.buf_.data() + i;
            outL = cubic(t, p[1], p[0], p[-1], p[-2]);
            outR = cubic(t, q[1], q[0], q[-1], q[-2]);
        } else {
            outL = l.readCubic(delayFrames);
            outR = r.readCubic(delayFrames);
        }
    }

    // Interpolasi Lagrange enam titik: redaman nada tinggi jauh lebih kecil daripada kubik. Untuk jalur reverb
    // bermodulasi, tempat sinyal yang sama dibaca berulang-ulang.
    float readSixPoint(float delayFrames) const {
        const float d = std::min(std::max(delayFrames, 2.0f), static_cast<float>(max_ - 3));
        const int whole = static_cast<int>(d);
        const float t = d - static_cast<float>(whole);
        const float p2 = t + 2.0f, p1 = t + 1.0f, m1 = t - 1.0f, m2 = t - 2.0f, m3 = t - 3.0f;
        const float left = p2 * p1, right = m2 * m3;
        // Keenam sampel hampir selalu bersebelahan di buffer; cek lilitan per sampel hanya di ujungnya.
        float y0, y1, y2, y3, y4, y5;
        int i = write_ - whole;
        if (i < 0) i += static_cast<int>(buf_.size());
        if (i >= 3 && i + 2 < static_cast<int>(buf_.size())) {
            const float* p = buf_.data() + i;
            y0 = p[2];
            y1 = p[1];
            y2 = p[0];
            y3 = p[-1];
            y4 = p[-2];
            y5 = p[-3];
        } else {
            y0 = at(whole - 2);
            y1 = at(whole - 1);
            y2 = at(whole);
            y3 = at(whole + 1);
            y4 = at(whole + 2);
            y5 = at(whole + 3);
        }
        return -p1 * t * m1 * right * y0 / 120.0f + p2 * t * m1 * right * y1 / 24.0f -
               left * m1 * right * y2 / 12.0f + left * t * right * y3 / 12.0f - left * t * m1 * m3 * y4 / 24.0f +
               left * t * m1 * m2 * y5 / 120.0f;
    }

private:
    static float cubic(float t, float a, float b, float c, float e) {
        return b + 0.5f * t * (c - a + t * (2.0f * a - 5.0f * b + 4.0f * c - e + t * (3.0f * (b - c) + e - a)));
    }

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
