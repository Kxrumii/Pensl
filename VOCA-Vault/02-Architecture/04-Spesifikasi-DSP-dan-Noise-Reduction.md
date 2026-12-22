---
title: "Spesifikasi DSP dan Noise Reduction — VOCA"
type: specification
status: needs-review
updated: 2026-12-18
tags: [voca, dsp, noise-reduction, audio]
---

# Spesifikasi DSP dan Noise Reduction

Kembali ke [[README|Beranda VOCA]].

## 1. DSP studio (`:dsp`)

`StudioDspChain` menyusun tahap pemrosesan yang dapat diatur lewat `StudioDspConfig` dan `StudioPreset`. `StudioProcessingPipeline` menjalankan Noise Reduction lebih dulu (bila dipilih), lalu rantai berikut dengan urutan sesuai kode:

| Tahap | Kelas | Fungsi |
|---|---|---|
| High-pass | `HighPassFilter` | Memotong gemuruh frekuensi rendah |
| Pre-gain otomatis | `StudioDspChain` | Menyamakan level masuk (bila diaktifkan) |
| Soft expander | `SoftExpander` | Menekan noise di antara kalimat |
| EQ 3 band | `ParametricEq3Band` | Membentuk warna suara |
| De-esser | `DeEsser` | Mengurangi desis berlebih |
| Kompresor | `DynamicRangeCompressor` | Meratakan dinamika |
| Normalisasi | `LoudnessNormalizer` | Menyamakan loudness (LUFS) |
| Limiter | `PeakLimiter` | Mencegah clipping |

Pendukung: `NoiseFloorAnalyzer` (mengukur noise floor untuk ambang expander), `BiquadFilter`, `AudioMixer`, `WavCodec`. `PracticeAudioAnalyzer` adalah analisis offline pada WAV hasil rekam: puncak waveform, durasi bicara lewat VAD adaptif, rasio jeda dan jeda panjang.

### Pemetaan ke node V2 (Tahap 2)

| Tahap v1 | Node V2 (id) | Catatan |
|---|---|---|
| High-pass | HPF (14) | 4 pole, `hpfCutoffHz` |
| Pre-gain otomatis | Gain (10) | Nilainya dari `AutoLevel` (HPF dulu, batas puncak +6 dB dan maksimum 24 dB) |
| Soft expander | Expander (16) | Ambang otomatis diukur sesudah pre-gain, dijepit −56 sampai −42 dB |
| EQ 3 band | EQ3 (15) | Shelf rendah, peaking tengah, shelf tinggi |
| De-esser | De-esser (17) | Split-band, stereo-linked |
| Kompresor | Kompresor (18) | Stereo-linked |
| Normalisasi LUFS | Gain (10) | Bukan node: `AutoLevel` mengukur LUFS prefiks sampai kompresor, hasilnya jadi parameter Gain (±24 dB) |
| Limiter | Limiter (19) | Lookahead 240 frame |
| Noise Reduction | `NOISE_REDUCTION` (40, hanya Kotlin) | Offline: sumber diganti cache hasil render, lihat [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]] bagian 11 |

Paritas dengan `:dsp` diuji lewat vektor emas (host) dan tes perangkat; `:dsp` tetap dipertahankan sebagai acuan sampai dipensiunkan.

Tes unit ada untuk seluruh tahap di atas. Hasil tes lulus membuktikan perilaku pada sinyal sintetis, bukan kualitas suara pada rekaman nyata.

## 2. Noise Reduction

Noise Reduction adalah neural network yang menekan derau pada rekaman dan berjalan sepenuhnya di perangkat. Runtime-nya sherpa-onnx 2.0.3 dengan onnxruntime 1.28.2, dibawa sebagai AAR yang diambil lewat `scripts/fetch_native_aars.sh`.

| Model | Sample rate | RAM disarankan | Ukuran | Catatan |
|---|---|---|---|---|
| GTCRN | 16 kHz | 2 GB | ±0,5 MB | Paling cepat |
| DPDFNet Base | 16 kHz | 2 GB | ±8,4 MB | Cepat dan alami |
| DPDFNet2 48k | 48 kHz | 4 GB | ±10,1 MB | 48 kHz penuh |
| DPDFNet8 | 16 kHz | 4 GB | ±13,9 MB | Paling halus |
| MossFormer2 INT8 | 48 kHz | 6 GB | ±90 MB | Kuat untuk noise keras. Perangkat kuat saja, ada peringatan |

Nilai ukuran diambil dari `AiModelCatalog.kt`. Catatan kecepatan (RTF) di katalog berasal dari benchmark sebelumnya dan belum diverifikasi ulang di build ini.

### Karakter MossFormer2

MossFormer2 menekan noise keras dan membersihkan jeda dengan baik, tapi noise di atas 2 kHz yang menempel di bawah suara hampir tidak berkurang. Pada rekaman ruangan hening dengan suara pelan, DPDFNet lebih bersih di band itu. Keputusannya ada di D-052.

| Band (di dalam segmen bicara) | Raw | MossFormer2 | MossFormer2 dengan gain masukan besar | DPDFNet8 |
|---|---|---|---|---|
| 500–2000 Hz | −26,3 | −34,4 | −34,5 | −28,4 |
| 2000–5000 Hz | −27,9 | −28,1 | −28,5 | −40,4 |
| 5000–7800 Hz | −36,5 | −39,8 | −39,9 | −46,8 |

Angka adalah noise relatif terhadap level suara (dB, persentil 10), makin kecil makin baik. Tiga kolom pertama dari satu rekaman yang sama (15,8 detik), kolom DPDFNet8 dari rekaman lain, jadi hanya pendekatan. Belum ada uji dengar terstruktur.

### Distribusi model

Model tidak dibundel di AAB. `AiModelManager` mengunduhnya sekali ke `filesDir/models/` setelah pengguna meminta, memverifikasi SHA-256, lalu menandai status `ModelDownloadStatus` (`NOT_DOWNLOADED`, `DOWNLOADING`, `READY`, `FAILED`). Setelah model tersedia, pemrosesan berjalan tanpa jaringan. Permission `INTERNET` ada hanya untuk unduhan ini, dan audio tidak pernah dikirim ke luar perangkat.

Hal yang masih harus diselesaikan (issue #10):

- Lisensi model sudah diperiksa di repo asalnya (tabel di bawah). Lisensi runtime sherpa-onnx (Apache-2.0) ditampilkan terpisah di #15.
- Hosting model sudah dipindah ke GitHub Release proyek ini (tag `models-v1`), lengkap dengan teks lisensi tiap model sebagai berkas terlampir. SHA-256 di `AiModelCatalog` tetap diperiksa saat unduh.
- Layar Model Noise Reduction menampilkan lisensi tiap model dan dialog atribusi, serta peringatan beserta ukuran berkas bila koneksi berbayar (`ACCESS_NETWORK_STATE`).
- Tangani unduhan parsial, batal, ulang dan penyimpanan penuh.
- Ganti istilah "AI" dan "Model AI" di UI dengan "Noise Reduction" dan "Noise Reduction models" (issue #9, #52, D-047).

### Hosting dan lisensi model (diperiksa 18 Des 2026)

| Model | Lisensi | Sumber asli | Jalur salinan |
|---|---|---|---|
| GTCRN | MIT (Rong Xiaobin, 2024) | github.com/Xiaobin-Rong/gtcrn | rilis `speech-enhancement-models` di k2-fsa/sherpa-onnx |
| DPDFNet Base, DPDFNet2 48 kHz, DPDFNet8 | Apache-2.0 | github.com/ceva-ip/DPDFNet | rilis `speech-enhancement-models` di k2-fsa/sherpa-onnx |
| MossFormer2 SE 48K INT8 | Apache-2.0 | github.com/modelscope/ClearerVoice-Studio dan checkpoint alibabasglab/MossFormer2_SE_48K | ekspor INT8 di Hugging Face (ipsilondev), model card Apache-2.0 |

Semua berkas sudah dicocokkan dengan SHA-256 di katalog sebelum diunggah ke `models-v1`. Berkas model tidak diubah. Hasil ekspor INT8 MossFormer2 dibuat pihak ketiga dari checkpoint Alibaba, jadi keaslian bobotnya mengandalkan model card dan checksum, bukan verifikasi sendiri.

## 3. Memori dan pemrosesan per potongan

`StudioProcessingPipeline` menyimpan audio sebagai `FloatArray` dan beberapa salinannya hidup bersamaan (mentah, hasil denoiser, salinan kerja DSP, cache). Hasil ukur `StudioHeapProfileTest` di emulator Pixel_10a (Android 37, batas heap 192 MB, WAV sintetis 48 kHz mono):

| Mode | Rekaman | Puncak heap Java | Per sampel | Native | Hasil |
|---|---|---|---|---|---|
| DSP saja | 1 menit | 87 MB | 32 B | 0 | ok |
| DSP saja | 2 menit | 175 MB | 32 B | 0 | ok |
| DSP saja | 4 menit | - | - | - | OOM |
| DPDFNet 48 kHz | 1 menit | 98 MB | 36 B | 100 MB | ok |
| DPDFNet 48 kHz | 2 menit | - | - | - | OOM |
| GTCRN | 1 menit | 120 MB | 44 B | 33 MB | ok |
| GTCRN | 2 menit | - | - | - | OOM |

Dengan `largeHeap` (batas 576 MB), GTCRN memproses rekaman 3 menit (puncak 362 MB) dan guard menolak rekaman 4 menit. MossFormer2 tidak diukur karena membutuhkan RAM 6 GB dan emulator hanya punya 2 GB. Hasil ini dari emulator, bukan HP fisik; guard membaca `maxMemory()` tiap perangkat.

Pemrosesan per potongan (#27, D-036) sudah diterapkan untuk DSP saja, GTCRN, dan DPDFNet:

- Rantai DSP berjalan dalam empat lintasan atas sumber dan tujuan sampel: statistik masukan (LUFS, puncak), noise floor untuk ambang expander otomatis, LUFS setelah kompresor, lalu normalisasi, limiter lookahead, dan penulisan WAV. Filter membawa state antar potongan, dan limiter menahan ekor lookahead di sambungan.
- Noise Reduction Sherpa memproses jendela sekitar 19,2 detik dengan overlap 1 detik dan crossfade cosine. Hasil perantara disimpan sebagai berkas float32 (`*_denoised.f32`) yang sekaligus menjadi cache.
- MossFormer2 tetap memakai jalur lama yang memuat seluruh rekaman dan dijaga `StudioMemoryGuard`. Keputusan sementara yang konservatif; jalur per potongan untuk model ini ditunda karena tidak bisa diukur di emulator (butuh RAM 6 GB).

Hasil ukur di emulator (batas heap 576 MB dengan `largeHeap`, puncak heap Java):

| Mode | Rekaman | Puncak heap Java | Native | Waktu |
|---|---|---|---|---|
| DSP saja | 1 / 10 / 20 menit | 3 / 5 / 6 MB | 0 | 3,7 / 33 / 66 detik |
| GTCRN | 1 / 10 / 20 menit | 23 / 25 / 27 MB | 19 / 14 / 22 MB | 5,8 / 59 / 116 detik |
| DPDFNet 48 kHz | 10 menit | 24 MB | 51 MB | 2 menit |

Heap hampir tetap terhadap durasi. Kesetaraan dengan rantai lama diuji pada sinyal sintetis 70 sampai 90 detik: selisih LUFS keluaran 0,32 LU, puncak sama, noise floor selisih 0,2 dB, tidak ada klik di sambungan jendela. Dari jendela kedua, level per detik hasil Sherpa bisa berbeda sampai sekitar 6 dB dari pemrosesan utuh (state rekuren mulai ulang tiap jendela). Pada sinyal uji ini belum jelas seberapa besar pengaruhnya ke ucapan asli, jadi perlu didengar langsung di perangkat dengan ucapan nyata sebelum rilis.

## 4. Catatan validitas

- Ambang DSP dan preset adalah nilai awal. Dengarkan hasil pada rekaman nyata di beberapa perangkat sebelum menyebutnya baik.
- dBFS dan LUFS yang tampil adalah level digital. Perangkat, gain mikrofon dan AGC membuat nilai antarperangkat tidak sebanding.
- Pembacaan audio, penulisan WAV, DSP dan pembaruan UI dipisahkan. Jangan mengirim event UI per sampel tanpa pembatasan laju.

## 5. Ditunda ke v1.1 atau lebih

Analisis ucapan yang ada di rancangan awal tidak masuk v1: STT (Whisper melalui sherpa-onnx), WPM, kandidat filler, skor monoton dan pitch (YIN). Alasannya ada di D-004 sampai D-007 pada [[06-Project-Management/02-Decision-Log|Decision Log]]. Bila dikerjakan kemudian, mulai dari PoC dengan ambang numerik yang ditetapkan sebelum pengujian (WER/CER, recall, RTF, peak RAM, perangkat minimum), dan jangan menyebutnya akurat sebelum lulus ambang itu.
