// Keluaran Oboe untuk EngineCore: satu stream stereo float 48 kHz, buffer adaptif, dan pembukaan ulang saat
// stream terputus (mis. headphone dicabut). Callback hanya memanggil EngineCore::renderBlock; semua kueri
// stream, penyesuaian buffer, dan pembukaan ulang berjalan di thread kontrol milik kelas ini.
#pragma once

#include <memory>
#include <string>

namespace engine {

class EngineCore;

struct StreamInfo {
    int sampleRate = 0;
    int framesPerBurst = 0;
    int bufferFrames = 0;    // ukuran buffer yang sedang dipakai (frame)
    int xruns = 0;           // kumulatif sejak start(), termasuk stream sebelum pembukaan ulang
    double latencyMs = 0.0;  // < 0 bila tidak tersedia
    int api = 0;             // oboe::AudioApi: 0 Unspecified, 1 OpenSLES, 2 AAudio
    int performanceMode = 0; // oboe::PerformanceMode yang benar-benar didapat
    int sharingMode = 0;     // oboe::SharingMode yang benar-benar didapat
    int reopenCount = 0;     // berapa kali stream dibuka ulang
    bool running = false;
};

class OboeOutput {
public:
    OboeOutput();
    ~OboeOutput();  // memanggil stop()

    // Membuka stream dan memulai thread kontrol. burstMultiplier = ukuran buffer awal dalam kelipatan burst
    // (dijepit ke 1..kMaxBurstMultiplier). `core` harus hidup sampai stop(). false + *error bila gagal.
    bool start(EngineCore& core, int burstMultiplier, std::string* error);
    // Idempoten dan aman dipanggil saat stream berjalan atau sedang dibuka ulang.
    void stop();
    bool running() const;  // started dan stream sedang terbuka (false selama pembukaan ulang)
    bool started() const;  // start() sudah berhasil dan stop() belum dipanggil, termasuk saat dibuka ulang
    StreamInfo info() const;

    // Kait uji: memaksa pembukaan ulang seolah stream terputus, dan menambah hitungan xrun palsu.
    void debugForceReopen();
    void debugInjectXruns(int n);
    // Kait uji: pembukaan ulang berikutnya menahan stream tertutup selama `ms` milidetik sebelum membuka yang baru.
    void debugHoldReopen(int ms);

    static constexpr int kMaxBurstMultiplier = 4;

private:
    struct Impl;
    std::shared_ptr<Impl> impl_;  // shared karena Oboe memegang callback lewat shared_ptr
};

}  // namespace engine
