// Antarmuka node pemroses audio. Semua node bekerja stereo float 48 kHz.
#pragma once

namespace engine {

struct StereoIn {
    const float* l;
    const float* r;
};

struct StereoOut {
    float* l;
    float* r;
};

class Node {
public:
    virtual ~Node() = default;

    virtual int paramCount() const = 0;
    // Nilai dibersihkan (NaN, tak hingga, di luar rentang) lalu dihaluskan 10 ms. Indeks di luar rentang diabaikan.
    virtual void setParam(int index, float value) = 0;
    // Mengalokasikan memori. Dipanggil di thread non-real-time sebelum render.
    virtual void prepare() = 0;
    // Membersihkan keadaan (buffer, ekor) dan memasang nilai target parameter langsung tanpa ramp.
    virtual void reset() = 0;
    virtual int latencyFrames() const { return 0; }
    virtual int tailFrames() const { return 0; }

    // `inputs` berisi `inputCount` masukan yang selalu valid (masukan tak tersambung berisi senyap).
    // `out` boleh sama dengan inputs[0] (pemrosesan di tempat). Frame <= kMaxBlock. Tanpa alokasi.
    virtual void process(const StereoIn* inputs, int inputCount, StereoOut out, int frames) = 0;
};

}  // namespace engine
