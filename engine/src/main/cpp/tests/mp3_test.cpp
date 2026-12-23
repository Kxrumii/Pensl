// Tes pembungkus encoder MP3 (LAME): ukuran keluaran, header frame, dan frame info di awal berkas.
#include <algorithm>
#include <cmath>
#include <cstring>
#include <string>
#include <vector>

#include "../io/mp3_stream.h"
#include "test_harness.h"

using engine::Mp3Stream;

namespace {

std::vector<float> tone(int frames, int channels) {
    std::vector<float> x(static_cast<size_t>(frames) * static_cast<size_t>(channels));
    for (int i = 0; i < frames; ++i)
        for (int c = 0; c < channels; ++c)
            x[static_cast<size_t>(i * channels + c)] =
                static_cast<float>(0.5 * std::sin(6.283185307179586 * 440.0 * (c + 1) * i / 48000.0));
    return x;
}

std::vector<unsigned char> encodeAll(Mp3Stream& s, const std::vector<float>& x, int channels, int block) {
    std::vector<unsigned char> out;
    const int frames = static_cast<int>(x.size()) / channels;
    bool ok = true;
    for (int done = 0; done < frames && ok; done += block)
        ok = s.encode(x.data() + done * channels, std::min(block, frames - done), out);
    CHECK(ok);
    CHECK(s.finish(out));
    return out;
}

bool contains(const std::vector<unsigned char>& data, const char* text) {
    return std::search(data.begin(), data.end(), text, text + std::strlen(text)) != data.end();
}

}  // namespace

TEST(mp3_cbr_stereo_has_expected_size_and_header) {
    auto s = Mp3Stream::create(48000, 2, 192, -1);
    CHECK(s != nullptr);
    if (!s) return;
    const auto out = encodeAll(*s, tone(48000, 2), 2, 4096);
    // Satu detik pada 192 kbps = 24.000 byte, ditambah jeda encoder dan frame info.
    CHECK_NEAR(static_cast<double>(out.size()), 24000.0, 2400.0);
    CHECK(out.size() > 4 && out[0] == 0xFF && (out[1] & 0xE0) == 0xE0);
    CHECK(out.size() > 4 && (out[2] >> 4) == 11);  // indeks bitrate 192 kbps MPEG-1 layer III
    const auto header = s->headerFrame();
    CHECK(!header.empty() && header.size() <= out.size());
    CHECK(contains(header, "Info"));
}

TEST(mp3_vbr_mono_writes_xing_header) {
    auto s = Mp3Stream::create(44100, 1, 0, 2);
    CHECK(s != nullptr);
    if (!s) return;
    const auto out = encodeAll(*s, tone(44100, 1), 1, 1000);
    CHECK(out.size() > 1000);
    CHECK(contains(s->headerFrame(), "Xing"));
}

TEST(mp3_rejects_bad_settings_and_sanitizes_input) {
    CHECK(Mp3Stream::create(96000, 2, 192, -1) == nullptr);
    CHECK(Mp3Stream::create(48000, 3, 192, -1) == nullptr);
    CHECK(Mp3Stream::create(48000, 2, 0, -1) == nullptr);
    auto s = Mp3Stream::create(48000, 2, 128, -1);
    CHECK(s != nullptr);
    if (!s) return;
    std::vector<float> bad(9600, std::nanf(""));
    bad[1] = 1e30f;
    std::vector<unsigned char> out;
    CHECK(s->encode(bad.data(), 4800, out));
    CHECK(s->finish(out));
    CHECK(!out.empty());
}
