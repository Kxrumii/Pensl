// Pembungkus LAME untuk encode MP3 per blok dari sampel float berselang-seling. Dipakai JNI dan tes host.
#pragma once

#include <memory>
#include <vector>

struct lame_global_struct;

namespace engine {

class Mp3Stream {
public:
    // vbrQuality < 0 berarti CBR pada bitrateKbps; selain itu VBR 0 (terbaik) sampai 9. nullptr bila setelan
    // tidak didukung (rate 32/44,1/48 kHz, 1 atau 2 kanal).
    static std::unique_ptr<Mp3Stream> create(int sampleRate, int channels, int bitrateKbps, int vbrQuality);
    ~Mp3Stream();
    Mp3Stream(const Mp3Stream&) = delete;
    Mp3Stream& operator=(const Mp3Stream&) = delete;

    // Byte keluaran ditambahkan ke out. NaN dianggap senyap dan sampel dijepit ke +-1.
    bool encode(const float* interleaved, int frames, std::vector<unsigned char>& out);
    bool finish(std::vector<unsigned char>& out);
    // Frame Info/Xing yang harus ditulis ulang di awal aliran sesudah finish (jeda encoder dan tabel seek).
    std::vector<unsigned char> headerFrame() const;

    int channels() const { return channels_; }

private:
    Mp3Stream(lame_global_struct* lame, int channels) : lame_(lame), channels_(channels) {}

    lame_global_struct* lame_;
    int channels_;
    std::vector<float> clean_;
    std::vector<unsigned char> buffer_;
};

}  // namespace engine
