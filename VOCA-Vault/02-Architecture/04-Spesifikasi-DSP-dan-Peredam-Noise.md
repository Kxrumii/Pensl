---
title: "Spesifikasi DSP dan Peredam Noise — VOCA"
type: specification
status: needs-review
updated: 2026-12-18
tags: [voca, dsp, peredam-noise, audio]
---

# Spesifikasi DSP dan Peredam Noise

Kembali ke [[README|Beranda VOCA]].

## 1. DSP studio (`:dsp`)

`StudioDspChain` menyusun tahap pemrosesan yang dapat diatur lewat `StudioDspConfig` dan `StudioPreset`. `StudioProcessingPipeline` menjalankan Peredam Noise lebih dulu (bila dipilih), lalu rantai berikut dengan urutan sesuai kode:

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

Tes unit ada untuk seluruh tahap di atas. Hasil tes lulus membuktikan perilaku pada sinyal sintetis, bukan kualitas suara pada rekaman nyata.

## 2. Peredam Noise

Peredam Noise adalah neural network yang menekan derau pada rekaman dan berjalan sepenuhnya di perangkat. Runtime-nya sherpa-onnx 2.0.3 dengan onnxruntime 1.28.2, dibawa sebagai AAR yang diambil lewat `scripts/fetch_native_aars.sh`.

| Model | Sample rate | RAM disarankan | Ukuran | Catatan |
|---|---|---|---|---|
| GTCRN | 16 kHz | 2 GB | ±0,5 MB | Paling cepat |
| DPDFNet Base | 16 kHz | 2 GB | ±8,4 MB | Cepat dan alami |
| DPDFNet2 48k | 48 kHz | 4 GB | ±10,1 MB | 48 kHz penuh |
| DPDFNet8 | 16 kHz | 4 GB | ±13,9 MB | Paling halus |
| MossFormer2 INT8 | 48 kHz | 6 GB | ±90 MB | Perangkat kuat saja, ada peringatan |

Nilai ukuran diambil dari `AiModelCatalog.kt`. Catatan kecepatan (RTF) di katalog berasal dari benchmark sebelumnya dan belum diverifikasi ulang di build ini.

### Distribusi paket

Model tidak dibundel di AAB. `AiModelManager` mengunduhnya sekali ke `filesDir/models/` setelah pengguna meminta, memverifikasi SHA-256, lalu menandai status `ModelDownloadStatus` (`NOT_DOWNLOADED`, `DOWNLOADING`, `READY`, `FAILED`). Setelah paket tersedia, pemrosesan berjalan tanpa jaringan. Permission `INTERNET` ada hanya untuk unduhan ini, dan audio tidak pernah dikirim ke luar perangkat.

Hal yang masih harus diselesaikan (issue #10):

- Verifikasi lisensi tiap model dan runtime di repo asalnya.
- Tentukan hosting model. MossFormer2 saat ini di Hugging Face pribadi.
- Tangani unduhan parsial, batal, ulang dan penyimpanan penuh.
- Ganti istilah "AI" dan "Model AI" di UI dengan "Peredam Noise" dan "Paket Peredam Noise" (issue #9, D-033).

## 3. Catatan validitas

- Ambang DSP dan preset adalah nilai awal. Dengarkan hasil pada rekaman nyata di beberapa perangkat sebelum menyebutnya baik.
- dBFS dan LUFS yang tampil adalah level digital. Perangkat, gain mikrofon dan AGC membuat nilai antarperangkat tidak sebanding.
- Pembacaan audio, penulisan WAV, DSP dan pembaruan UI dipisahkan. Jangan mengirim event UI per sampel tanpa pembatasan laju.

## 4. Ditunda ke v1.1 atau lebih

Analisis ucapan yang ada di rancangan awal tidak masuk v1: STT (Whisper melalui sherpa-onnx), WPM, kandidat filler, skor monoton dan pitch (YIN). Alasannya ada di D-004 sampai D-007 pada [[06-Project-Management/02-Decision-Log|Decision Log]]. Bila dikerjakan kemudian, mulai dari PoC dengan ambang numerik yang ditetapkan sebelum pengujian (WER/CER, recall, RTF, peak RAM, perangkat minimum), dan jangan menyebutnya akurat sebelum lulus ambang itu.
