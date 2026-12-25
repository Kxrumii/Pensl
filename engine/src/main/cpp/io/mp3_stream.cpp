#include "mp3_stream.h"

#include <lame.h>

#include <cmath>
#include <cstdarg>

namespace engine {

namespace {
constexpr int kMaxFrames = 4096;
constexpr size_t kBufferBytes = kMaxFrames * 5 / 4 + 7200;  // batas yang disarankan lame.h

// LAME mencetak ke stderr bila tidak diganti.
void silent(const char*, va_list) {}
}  // namespace

std::unique_ptr<Mp3Stream> Mp3Stream::create(int sampleRate, int channels, int bitrateKbps, int vbrQuality) {
    if (sampleRate != 32000 && sampleRate != 44100 && sampleRate != 48000) return nullptr;
    if (channels != 1 && channels != 2) return nullptr;
    if (vbrQuality < 0 && (bitrateKbps < 32 || bitrateKbps > 320)) return nullptr;
    if (vbrQuality > 9) return nullptr;
    lame_global_struct* lame = lame_init();
    if (lame == nullptr) return nullptr;
    lame_set_errorf(lame, silent);
    lame_set_debugf(lame, silent);
    lame_set_msgf(lame, silent);
    lame_set_num_channels(lame, channels);
    lame_set_in_samplerate(lame, sampleRate);
    lame_set_out_samplerate(lame, sampleRate);
    lame_set_mode(lame, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_quality(lame, 2);
    lame_set_write_id3tag_automatic(lame, 0);  // tag ID3 ditulis aplikasi
    if (vbrQuality < 0) {
        lame_set_VBR(lame, vbr_off);
        lame_set_brate(lame, bitrateKbps);
    } else {
        lame_set_VBR(lame, vbr_default);
        lame_set_VBR_q(lame, vbrQuality);
    }
    if (lame_init_params(lame) < 0) {
        lame_close(lame);
        return nullptr;
    }
    auto stream = std::unique_ptr<Mp3Stream>(new Mp3Stream(lame, channels));
    stream->buffer_.resize(kBufferBytes);
    return stream;
}

Mp3Stream::~Mp3Stream() { lame_close(lame_); }

bool Mp3Stream::encode(const float* interleaved, int frames, std::vector<unsigned char>& out) {
    for (int done = 0; done < frames; done += kMaxFrames) {
        const int n = frames - done < kMaxFrames ? frames - done : kMaxFrames;
        const float* in = interleaved + static_cast<size_t>(done) * static_cast<size_t>(channels_);
        clean_.resize(static_cast<size_t>(n) * static_cast<size_t>(channels_));
        for (size_t i = 0; i < clean_.size(); ++i) {
            const float x = in[i];
            clean_[i] = std::isfinite(x) ? std::fmin(std::fmax(x, -1.0f), 1.0f) : 0.0f;
        }
        const int size = static_cast<int>(buffer_.size());
        const int written =
            channels_ == 2
                ? lame_encode_buffer_interleaved_ieee_float(lame_, clean_.data(), n, buffer_.data(), size)
                : lame_encode_buffer_ieee_float(lame_, clean_.data(), clean_.data(), n, buffer_.data(), size);
        if (written < 0) return false;
        out.insert(out.end(), buffer_.begin(), buffer_.begin() + written);
    }
    return true;
}

bool Mp3Stream::finish(std::vector<unsigned char>& out) {
    const int written = lame_encode_flush(lame_, buffer_.data(), static_cast<int>(buffer_.size()));
    if (written < 0) return false;
    out.insert(out.end(), buffer_.begin(), buffer_.begin() + written);
    return true;
}

std::vector<unsigned char> Mp3Stream::headerFrame() const {
    std::vector<unsigned char> frame(2880);
    const size_t n = lame_get_lametag_frame(lame_, frame.data(), frame.size());
    frame.resize(n <= frame.size() ? n : 0);
    return frame;
}

}  // namespace engine
