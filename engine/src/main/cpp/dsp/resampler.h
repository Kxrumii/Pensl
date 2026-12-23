// Resampler offline: sinc berjendela Kaiser dengan tabel fase yang diinterpolasi. Posisi dihitung dengan bilangan
// bulat, jadi tidak bergeser pada berkas panjang dan hasilnya tidak bergantung pada ukuran blok.
// Dipakai saat impor (dan ekspor di Tahap 4b), bukan di callback audio.
#pragma once

#include <cstdint>
#include <vector>

namespace engine {

class Resampler {
public:
    Resampler(int inRate, int outRate, int channels);

    // `in` berisi `frames` frame berselang-seling. Keluaran yang sudah bisa dihitung ditambahkan ke `out`.
    void process(const float* in, int frames, std::vector<float>& out);
    // Mengeluarkan sisa frame di ujung. Sesudahnya objek tidak dipakai lagi.
    void finish(std::vector<float>& out);

private:
    void produce(std::vector<float>& out, int64_t limit);

    int channels_;
    int64_t up_ = 1, down_ = 1;  // rasio sesudah disederhanakan: up_/down_ = outRate/inRate
    int half_ = 0;               // setengah panjang filter, dalam sampel masukan
    std::vector<float> table_;   // (kPhases + 1) x (2 * half_)
    std::vector<float> buffer_;  // masukan yang masih dibutuhkan, berselang-seling
    int64_t base_ = 0;           // indeks absolut frame pertama di buffer_
    int64_t total_ = 0;          // jumlah frame masukan yang sudah diterima
    int64_t pos_ = 0, rem_ = 0;  // waktu keluaran berikutnya = pos_ + rem_ / up_
};

}  // namespace engine
