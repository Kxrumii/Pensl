---
title: "Hasil spike mesin audio real-time (Tahap 0)"
type: architecture
status: draft
updated: 2026-12-22
tags: [voca, v2, spike, performa, oboe, signalsmith]
---

# Hasil spike mesin audio real-time (Tahap 0)

Kembali ke [[README|Beranda VOCA]]. Konteks: [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]] dan [[03-Execution/06-Roadmap-V2]]. Kode spike ada di modul `:spike` (sekali pakai) pada branch `v2/audio-editor`.

> [!warning] Batas verifikasi
> Satu perangkat, satu sesi, tombol layar menyala dan HP sedang dicas. **Belum ada yang mendengarkan hasilnya**: semua penilaian kualitas suara di bawah hanya numerik (level dan peluruhan ekor). Algoritma di spike sengaja sederhana; angka beban bukan batas atas untuk mesin produksi.

## 1. Cara ukur

- **Perangkat:** Infinix X6871, Android 16, MT6895, RAM 11,7 GB. Suhu baterai 36 sampai 41 °C, sedang dicas, volume media 3 dari 15.
- **Stream:** Oboe 1.11.2, AAudio, mode low latency, sharing eksklusif, float stereo 48 kHz, burst 256 frame (anggaran waktu 5,33 ms per callback). Debug build dengan `-O3` untuk kode native.
- **Graf uji:** satu "set" = 9 node efek dalam dua cabang paralel (chorus + shimmer, doubler + ping-pong delay + filter sapuan), lalu saturasi, reverb FDN 8 jalur, dan limiter. "x2" berarti dua set berurutan (18 node), "x3" tiga set (27 node), "x4" empat set (36 node). Sumber berupa arpeggio sintetis.
- **Pengukur:** beban = durasi callback dibagi anggaran waktu callback. `us` = rata-rata durasi callback. `xrun` = underrun stream (terdengar sebagai putus). `miss` = callback yang melewati anggaran waktu, tapi belum tentu terdengar bila buffer menyerapnya.
- **Varian:** "naif" memakai `std::sin` dan `std::tanh` per sampel. "Dioptimasi" memakai aproksimasi parabola untuk sin dan rasional untuk tanh. Buffer "1×" = satu burst, "2×" = dua burst, dan seterusnya.

## 2. Temuan utama

**a. Frekuensi CPU membuat angka persen tidak stabil.** Thread audio berjalan di core prime (cpu7, maks 3,1 GHz), tapi frekuensinya turun sampai 500 MHz saat beban ringan dan naik sampai 2,85 GHz saat berat. Konfigurasi identik bisa menunjukkan beban 22% sampai 34%. Rata-rata penggunaan CPU thread hanya ±11% dari satu core, jadi `us` dan jumlah underrun lebih bisa dipercaya daripada persen.

**b. Buffer 1× burst terlalu mepet.** Dengan satu burst, jitter penjadwalan saja sudah cukup menimbulkan underrun (18 node: 11 sampai 16 underrun dalam 27 detik, walau `miss` = 0). Buffer 2× burst menghilangkannya pada beban yang sama, dengan latensi ±18 sampai 22 ms. Itu usulan titik awal untuk pratinjau.

**c. Optimasi sederhana memangkas ±30% waktu callback.** 18 node: dari ±3,0 ms jadi ±2,1 ms. Mesin produksi harus memakai pola ini (osilator LFO dan nonlinearitas murah, bukan fungsi pustaka per sampel), dan ruang optimasi lebih jauh masih ada (SIMD).

**d. ADPF (hint kinerja Oboe) tidak memberi beda berarti** di perangkat ini (18 node, 2×: 56 sampai 59% dengan ADPF, 57 sampai 58% tanpa; 27 node naif: sedikit lebih sedikit `miss`, tapi belum konsisten). Tidak dijadikan syarat.

**e. Flush-to-zero dipakai** di thread audio sejak awal. Pengaruhnya tidak diukur terpisah.

## 3. Angka

Rentang menunjukkan nilai terendah sampai tertinggi dari 2 sampai 3 sampel 5 detik per konfigurasi.

### 3.1 Varian naif

| Node | Buffer | Beban rata-rata | Puncak | Underrun | `miss` |
|---|---|---|---|---|---|
| 9 | 1× | 22 sampai 34% | 46 sampai 56% | 0 | 0 |
| 18 | 1× | 22 sampai 60% | 42 sampai 77% | 11 sampai 16 | 0 |
| 27 | 1× | 55 sampai 85% | 100 sampai 137% | 444 sampai 789 | 180 sampai 328 |
| 36 | 1× | 98 sampai 111% | 143 sampai 177% | 715 sampai 1223 | 944 sampai 1624 |
| 18 | 2× | 57 sampai 58% (±3,0 ms) | 72 sampai 90% | 0 sampai 1 | 0 |
| 27 | 2× | 63 sampai 81% | 103 sampai 106% | 1 | 105 sampai 138 |

### 3.2 Varian dioptimasi (shimmer granular)

| Node | Buffer | Beban rata-rata | Waktu callback | Puncak | Underrun | `miss` |
|---|---|---|---|---|---|---|
| 18 | 2× | 39% | ±2,1 ms | 58 sampai 63% | 0 | 0 |
| 27 | 2× | 52 sampai 53% | ±2,8 ms | 79% | 0 | 0 |
| 27 | 4× | 48 sampai 51% | ±2,6 ms | 84 sampai 91% | 0 | 0 |
| 36 | 4× | 62 sampai 68% | ±3,3 sampai 3,6 ms | 87 sampai 89% | 0 | 6 sampai 10 |

### 3.3 Uji ketahanan (27 node, dioptimasi, 2×, 11 menit)

| Menit | Suhu baterai | Beban rata-rata | Waktu callback | Underrun | `miss` kumulatif |
|---|---|---|---|---|---|
| 1 | 38,8 °C | 57% | 3,05 ms | 0 | 0 |
| 5 | 37,7 °C | 58% | 3,08 ms | 0 | 2 |
| 8 | 37,0 °C | 58% | 3,09 ms | 0 | 3 |
| 11 | 36,5 °C | 56% | 3,00 ms | 0 | 4 |

Suhu turun walau beban berjalan terus. Itu bukan bukti aman untuk pemakaian lama: HP sedang dicas dan suhu ruang tidak dicatat. Suhu CPU sebenarnya tidak terbaca (hanya suhu baterai).

### 3.4 Shimmer: granular vs Signalsmith Stretch (dioptimasi, 2×)

| Node | Pitch | Waktu callback | Puncak | Underrun | `miss` |
|---|---|---|---|---|---|
| 18 (2 shimmer) | granular | ±1,85 ms | 50 sampai 52% | 0 | 0 |
| 18 (2 shimmer) | Signalsmith | 3,3 sampai 3,5 ms | 97 sampai 103% | 0 | 31 sampai 39 |
| 27 (3 shimmer) | granular | 2,8 sampai 2,9 ms | 71 sampai 87% | 0 | 0 |
| 27 (3 shimmer) | Signalsmith | 4,0 sampai 4,2 ms | 147 sampai 193% | 4 | 568 sampai 766 |

Satu instans Signalsmith (`presetCheaper`, 1 kanal) menambah ±0,7 ms per callback 256 frame dibanding granular, dan bebannya "berduri" (puncak jauh di atas rata-rata). Rata-rata ditambah ±1,3 sampai 1,4 ms per tambahan tiga instans.

## 4. Pemeriksaan numerik hasil render offline

Tiga lalu enam file WAV 17 detik dirender di HP lewat graf yang sama (14 detik sumber + 3 detik ekor). Render offline sangat cepat: 17 detik audio selesai dalam 258 sampai 355 ms (sekitar 50× real-time) untuk satu set graf.

| File | Puncak | RMS 2 sampai 6 d | RMS ekor 14,2 sampai 15 d | RMS ekor 16 sampai 17 d |
|---|---|---|---|---|
| kering | -6,6 dBFS | -21,4 dB | senyap | senyap |
| granular umpan balik 0,38 | -1,0 dBFS | **-5,1 dB** | **-2,9 dB** | **-2,8 dB** |
| granular umpan balik 0,15 | -5,3 dBFS | -19,2 dB | -36,5 dB | -58,9 dB |
| granular umpan balik 0,08 | -5,4 dBFS | -19,2 dB | -36,5 dB | -62,9 dB |
| Signalsmith umpan balik 0,38 | -5,3 dBFS | -19,2 dB | -36,5 dB | -62,8 dB |
| Signalsmith umpan balik 0,15 | -5,4 dBFS | -19,2 dB | -36,5 dB | -62,9 dB |

**Temuan:** shimmer granular dengan umpan balik 0,38 tidak stabil. Loop-nya melaju sendiri, ekornya tetap keras tiga detik setelah sumber berhenti, dan hanya dibatasi limiter. Ini cacat rancangan spike (normalisasi gain reverb di jalur umpan balik), bukan bukti bahwa granular tak bisa dipakai, tapi artinya pengukuran beban granular pada konfigurasi default dilakukan pada sinyal yang rusak (beban CPU tetap sahih). Signalsmith stabil di kedua nilai umpan balik. RMS dan ekor sama persis antar varian stabil, jadi pengaruh shimmer pada level total kecil; **bedanya suara belum terukur dan harus didengar**.

File untuk didengarkan ada di HP: `/sdcard/Android/data/app.project.kel2.spike/files/` (`spike_dry.wav`, `spike_granular_fb15.wav`, `spike_granular_fb08.wav`, `spike_signalsmith_fb38.wav`, `spike_signalsmith_fb15.wav`, dan `spike_granular_fb38.wav` sebagai contoh yang tidak stabil). Menarik ke komputer: `adb pull /sdcard/Android/data/app.project.kel2.spike/files/`. File akan hilang bila aplikasi spike dihapus; render ulang hanya butuh beberapa detik.

## 5. Penilaian Gate 0

Gate: graf 8 sampai 10 node berjalan tanpa putus di HP uji.

**Lolos secara teknis.** 9 node jalan tanpa underrun di buffer 1×, dan sampai 27 node (dioptimasi) jalan tanpa underrun selama 11 menit di buffer 2×. Dua syarat tidak terpenuhi dan harus dicatat sebagai batas, bukan lolos penuh:
- Kualitas suara belum didengar.
- Hanya satu perangkat yang diukur.

**Usulan titik awal anggaran untuk Tahap 1** (hipotesis yang harus diverifikasi, bukan keputusan):
1. Buffer pratinjau 2× burst (±20 ms) sebagai bawaan, dengan opsi 4× bila terdeteksi underrun.
2. Anggaran sekitar 27 node setara efek ringan di HP kelas menengah. Pitch berbasis FFT dihitung sebagai beberapa node.
3. Signalsmith sebagai kandidat pitch berkualitas: batasi jumlah instans aktif (usulan: 2 pada buffer 2×), dan pindahkan kerja FFT-nya keluar dari callback bila memungkinkan (thread kerja dengan buffer tambahan) untuk meredam puncaknya.
4. Granular tetap jadi pilihan murah, dengan normalisasi gain umpan balik supaya loop stabil.
5. Indikator beban di UI dan batas node yang menyesuaikan perangkat.

**Belum dijawab oleh spike:** kualitas suara tiap algoritma, perilaku di HP lain, suhu CPU pada pemakaian lama tanpa dicas, dan dampak layar mati atau app di latar.

## 6. Pustaka pihak ketiga yang diuji

| Pustaka | Versi | Lisensi | Status |
|---|---|---|---|
| Oboe | 1.11.2 (Maven) | Apache-2.0 | Dipakai, disetujui |
| NDK | 29.0.14206865 | | Dipakai, disetujui |
| CMake | 3.22.1 | | Dipakai, disetujui |
| Signalsmith Stretch | commit 88061fd | MIT | Disetujui sebagai kandidat (D-077), disalin ke `spike/src/main/cpp/third_party/` |
| Signalsmith Linear | tag 0.6.6 | MIT | Dependensi Stretch, FFT bawaan |
