<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/store-assets/logo/pensl-mark-chalk.png" />
  <source media="(prefers-color-scheme: light)" srcset="docs/store-assets/logo/pensl-mark-pencil.png" />
  <img src="docs/store-assets/logo/pensl-mark-chalk.png" width="120" alt="Logo Pensl: huruf P bergaya sketsa dengan segitiga play dan tulisan ensl" />
</picture>

# Pensl

**Editor node efek audio real-time, Noise Reduction, dan konverter audio batch. Semua jalan di HP, tanpa internet.**

[![CI](https://github.com/Kxrumii/VOCA/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/Kxrumii/VOCA/actions/workflows/android-ci.yml)
![Versi](https://img.shields.io/badge/versi-2.0.0-2B547E)
![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26%2C_64--bit)-3DDC84?logo=android&logoColor=white)
![Target SDK](https://img.shields.io/badge/target_SDK-36-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![C++17](https://img.shields.io/badge/engine-C%2B%2B17_%2B_Oboe-00599C?logo=cplusplus&logoColor=white)
![Offline](https://img.shields.io/badge/offline-tanpa_akun_dan_iklan-1E1D1A)
![Bahasa](https://img.shields.io/badge/bahasa-Indonesia_%C2%B7_English-AE2D22)
[![Google Play](https://img.shields.io/badge/Google_Play-app.project.kel2-34A853?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=app.project.kel2)

[Tampilan](#tampilan) · [Fitur](#fitur) · [Privasi dan batas](#privasi-dan-batas) · [Arsitektur](#arsitektur) · [Build lokal](#build-lokal) · [Kontribusi](#kontribusi) · [Dokumentasi](#dokumentasi) · [Tim](#tim-dan-hak-cipta)

</div>

> [!NOTE]
> **Pensl 2.0.0** (sebelumnya VOCA) dikembangkan di branch `v2/audio-editor` untuk listing Google Play [`app.project.kel2`](https://play.google.com/store/apps/details?id=app.project.kel2). Catatan rilis ada di [docs/RELEASE_NOTES_2.0.0.md](docs/RELEASE_NOTES_2.0.0.md).

---

## Tentang Pensl

Pensl menggabungkan tiga jalur pakai di atas satu mesin audio real-time C++17:

- **Rekam & Rapikan Suara:** rekam 48 kHz mono, aktifkan Noise Reduction, pilih preset, bandingkan A/B (Asli vs Hasil), lalu ekspor cepat.
- **Audio Node Editor (Canvas):** rangkai dan hubungkan node efek secara visual langsung di atas graf DAG real-time. Noise Reduction tampil sebagai node nyata setelah Sumber sehingga alur dari mode Ringkas tetap transparan.
- **Audio Converter (Batch):** ubah banyak berkas audio atau video sekaligus ke WAV, FLAC, MP3 (LAME), M4A (AAC), atau Opus.

Seluruh pemrosesan berjalan langsung di perangkat. Tidak ada akun, iklan, atau server.

## Tampilan

Dua tema sketsa tersedia: **Pensil** (terang) dan **Kapur** (gelap), mengikuti pengaturan sistem atau dipilih manual di Pengaturan.

<table>
  <tr>
    <td align="center"><img src="docs/assets/readme/simple-paper.webp" width="220" alt="Simple Mode tema Pensil dengan waveform playhead tengah, Noise Reduction, preset suara, dan tombol ekspor" /></td>
    <td align="center"><img src="docs/assets/readme/canvas-paper.webp" width="220" alt="Canvas Mode tema Pensil menampilkan graf multi-node Pendar" /></td>
    <td align="center"><img src="docs/assets/readme/simple-chalkboard.webp" width="220" alt="Simple Mode tema Kapur dengan waveform playhead tengah, Noise Reduction, dan preset suara" /></td>
    <td align="center"><img src="docs/assets/readme/library-chalkboard.webp" width="220" alt="Beranda Pensl tema Kapur dengan kartu Converter, filter grup, dan daftar proyek" /></td>
  </tr>
  <tr>
    <td align="center"><sub>Simple Mode · Pensil</sub></td>
    <td align="center"><sub>Canvas Pendar · Pensil</sub></td>
    <td align="center"><sub>Simple Mode · Kapur</sub></td>
    <td align="center"><sub>Beranda · Kapur</sub></td>
  </tr>
</table>

<sub>Tangkapan layar diambil dari emulator Pixel 10a (build `2.0.0`).</sub>

## Fitur

**Rekam & Simple Mode**
- Rekam 48 kHz mono dengan jeda/lanjut, tetap berjalan saat layar terkunci (foreground service).
- Pemulihan rekaman yang terputus dan peringatan mikrofon dibisukan.
- Noise Reduction offline dengan lima model opsional (lihat [Model](#model-noise-reduction)).
- Waveform dengan playhead tengah, tombol loop, preset suara (*Tanpa efek*, *Natural*, *Podcast*, *Voiceover*, *Pendar*, *Ruang*, *Lo-Fi*), dan perbandingan A/B mulus.

**Audio Node Editor (Canvas)**
- Graf DAG tanpa siklus di atas mesin C++17 real-time (**Oboe 1.11.2** dengan **ADPF**).
- Node efek: Gain, Pan, Mix, HPF, EQ 3 & 5 band, Filter, Expander, De-esser, Compressor, Limiter, Saturation, Bitcrusher, Tremolo, Vibrato, Chorus, Flanger, Phaser, Doubler, Stereo Width, Delay, Reverb, Pitch (granular & HQ Signalsmith), dan Shimmer.
- Preset multi-node **Pendar (Glow)** (11 node: Dry, Pitch, Chorus, Shimmer, Mix, Saturation, EQ3, Limiter).
- Pan/zoom canvas, drag node, pencarian efek dengan ikon, undo/redo, serta kontrol yang bisa diringkas.

**Audio Converter & Ekspor**
- Konversi batch banyak berkas audio/video lewat menu utama atau menu Bagikan Android.
- Format keluaran: **WAV**, **FLAC**, **MP3** (LAME 3.100 LGPL), **M4A (AAC)**, dan **Opus** (Android 10+).
- Pengaturan sample rate, kanal (sumber/mono/stereo), bitrate, dan metadata tag.

**Beranda & penyimpanan**
- Grup proyek satu tingkat untuk merapikan daftar audio, plus hapus banyak proyek sekaligus lewat tekan lama (multi-select).
- Pembersihan cache LRU otomatis (`300 MiB` untuk cache PCM dan `200 MiB` untuk cache Noise Reduction) agar ruang penyimpanan HP tetap terkendali.

**Aksesibilitas & tampilan**
- Tema **Pensil** (terang) dan **Kapur** (gelap) dengan kontras chip aktif yang tegas.
- Opsi **Reduce Motion** di Pengaturan Tampilan.
- Bahasa Indonesia dan English.

## Privasi dan batas

- Tanpa akun, iklan, atau pengumpulan data. Seluruh berkas tersimpan di ruang privat aplikasi (`allowBackup="false"`).
- Internet hanya dipakai opsional saat mengunduh model Noise Reduction (diverifikasi SHA-256). Kebijakan lengkap: [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md).
- Hanya mendukung ABI **64-bit** (`arm64-v8a` dan `x86_64`) agar seluruh pustaka native sejajar halaman 16 KB (`0x4000`).
- Pada Infinix X6871 (Android 16, MT6896), beban callback preset terberat (`pendar`) turun ke `59,78%` (`burst=2`) / `37,71%` (`burst=3`), namun preemption paksa scheduler OS sesaat (11–32 ms) masih dapat memicu 1–2 xrun langka dalam 10 menit sebelum buffer adaptif memulihkan stream. Rincian: [VOCA-Vault/04-Quality/04-Validasi-D084-Pensl-V2.md](VOCA-Vault/04-Quality/04-Validasi-D084-Pensl-V2.md).

## Arsitektur

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/architecture-chalk.webp" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/architecture-pencil.webp" />
    <img src="docs/assets/readme/architecture-chalk.webp" width="100%" alt="Diagram arsitektur Pensl: Sumber (Rekam 48 kHz mono dan impor audio/video) menuju Noise Reduction offline (5 model opsional), masuk ke Mesin Audio C++17 (Graf DAG real-time dengan Oboe 1.11.2 dan ADPF) yang dipakai bersama oleh Simple Mode, Canvas, dan Converter, lalu ke Keluaran (Pemutar A/B dan ekspor WAV, FLAC, MP3, M4A, Opus)" />
  </picture>
</p>

| Modul | Isi |
| --- | --- |
| `:app` | UI Jetpack Compose (Material 3 + gaya sketsa Pensl), Room v6, perekaman, ekspor/converter, dan pembungkus model (`SherpaSpeechDenoiser`) |
| `:engine` | Mesin audio C++17 real-time (Oboe 1.11.2, ADPF), graf node DAG, DSP kreatif, renderer offline, dan encoder MP3 (`libmp3lame.so`) |
| `:dsp` | Implementasi acuan DSP murni Kotlin (filter, expander, EQ, de-esser, kompresor, limiter, analisis loudness, codec WAV) |

### Model Noise Reduction

Model dihosting di [GitHub Release `models-v1`](https://github.com/Kxrumii/VOCA/releases/tag/models-v1).

| Model | Ukuran | Karakter | Lisensi |
| --- | --- | --- | --- |
| GTCRN | 0,5 MB | Sangat cepat, cocok untuk noise yang stabil | MIT |
| DPDFNet Base | 8,4 MB | Cepat, distorsi vokal rendah | Apache-2.0 |
| DPDFNet2 48k | 10,1 MB | Detail vokal paling jernih | Apache-2.0 |
| DPDFNet8 (bawaan) | 13,9 MB | Vokal paling bulat dan halus | Apache-2.0 |
| MossFormer2 INT8 | 94,3 MB | Kuat untuk noise keras, butuh RAM 6 GB ke atas | Apache-2.0 |

## Build lokal

Gunakan **JDK lengkap** (bukan JRE) versi 25, karena Android Gradle Plugin memanggil `jlink`.

1. Siapkan native library (`sherpa-onnx` dan `onnxruntime`, diverifikasi SHA-256):

   ```bash
   ./scripts/fetch_native_aars.sh
   ```

2. Jalankan tes host C++, JVM, lint, build rilis, dan pemeriksaan alignment 16 KB:

   ```bash
   cmake -S engine/src/main/cpp -B /tmp/engine-build -DCMAKE_BUILD_TYPE=Release -DENGINE_BUILD_TESTS=ON
   cmake --build /tmp/engine-build -j --target engine_tests
   ctest --test-dir /tmp/engine-build --output-on-failure

   ./gradlew :dsp:test :engine:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleRelease :engine:assembleRelease
   ./scripts/check_manifest.sh
   ./scripts/check_sherpa_16kb.sh
   ./scripts/check_engine_16kb.sh engine/build/outputs/aar/engine-release.aar
   ```

3. Untuk `.aab` bertanda tangan, salin `keystore.properties.example` menjadi `keystore.properties` (jangan di-commit), isi kredensial upload keystore lokal, lalu jalankan `./gradlew bundleRelease`.

## Kontribusi

`main` adalah satu-satunya branch integrasi. Satu GitHub Issue = satu branch = satu Pull Request langsung ke `main` dengan **Squash and Merge** setelah review dan pemeriksaan lulus.

Jangan meng-commit kredensial rilis (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, service account JSON), native AAR besar (`app/libs/*.aar`), file model (`*.onnx`, `*.bin`, `*.tflite`), artefak build (`*.apk`, `*.aab`), rekaman pribadi (`*.wav`), atau folder IDE (`.idea/`).

## Dokumentasi

| Dokumen | Isi |
| --- | --- |
| [Kebijakan privasi](docs/PRIVACY_POLICY.md) | Data yang disimpan, izin, dan unduhan model |
| [Catatan rilis 2.0.0](docs/RELEASE_NOTES_2.0.0.md) | Isi rilis, perubahan dari 1.0.0, dan batas verifikasi |
| [Catatan rilis 1.0.0](docs/RELEASE_NOTES_1.0.0.md) | Arsip rilis VOCA 1.0.0 |
| [Listing Play Store](docs/store-assets/listing-id.md) | Teks listing (Indonesia dan [English](docs/store-assets/listing-en.md)) |
| [VOCA-Vault](VOCA-Vault/README.md) | Basis pengetahuan proyek: arsitektur, [Decision Log](VOCA-Vault/06-Project-Management/02-Decision-Log.md), dan hasil validasi |

## Tim dan hak cipta

Dikerjakan oleh tim kecil beranggotakan tiga orang. Hak cipta ada di tim, dan lisensi untuk dipakai ulang belum ditetapkan.

Kredit pihak ketiga:
- Audio real-time & DSP: [Oboe](https://github.com/google/oboe) (Apache-2.0), [Signalsmith Stretch](https://github.com/Signalsmith-Audio/signalsmith-stretch) (MIT), [Signalsmith Linear](https://github.com/Signalsmith-Audio/linear) (MIT), dan [LAME 3.100](https://lame.sourceforge.io) (`libmp3lame.so`, LGPL-2.0+; kode sumber di `engine/src/main/cpp/third_party/lame`).
- Noise Reduction: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0), [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), [GTCRN](https://github.com/Xiaobin-Rong/gtcrn) (MIT), [DPDFNet](https://github.com/ceva-ip/DPDFNet) (Apache-2.0), dan [MossFormer2](https://github.com/modelscope/ClearerVoice-Studio) (Apache-2.0).
- Tipografi: Architects Daughter dan Instrument Sans (SIL OFL 1.1).
- Audio contoh (`Sketsa Terakhir` / `Last Sketch`): komposisi piano orisinal yang dirender memakai sampel [Salamander Grand Piano V3](https://creativecommons.org/licenses/by/3.0/) (Yamaha C5, 48 kHz 24-bit) oleh Alexander Holm (CC-BY 3.0).

Teks lisensi lengkap tersedia di dalam aplikasi (menu Tentang).
