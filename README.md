# VOCA — Studio Vokal & Ruang Latihan Audio Lokal

Aplikasi Android native (**Kotlin**, **Jetpack Compose Material 3**) untuk merekam, berlatih, dan membersihkan suara sepenuhnya di perangkat. Dua mode utama berbagi satu mesin audio: **Mode Latihan** (ruang latihan modular) dan **Mode Record Studio** (rekam, Noise Reduction, efek studio, ekspor).

- **Package / applicationId:** `app.project.kel2` (namespace kode `id.voca.audio`)
- **Platform:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, Java `17`
- **Bahasa antarmuka:** Indonesia dan English, mengikuti bahasa sistem (dalam pengerjaan, [#9](../../issues/9))
- **Target rilis:** live di track **Production** Google Play paling lambat **8 Januari 2027**
- **Kebijakan privasi:** [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) · **Checklist rilis:** [docs/PLAYSTORE_CHECKLIST.md](docs/PLAYSTORE_CHECKLIST.md)

## Tim Pengembang
Tim Pengembang VOCA — LABKOMIF UIN Bandung.

## Arah v1

Rilis v1 dikerjakan bertahap supaya tenggat tetap aman:

1. **Build pengaman:** aplikasi dua mode yang sudah ada, ditambah perbaikan ketahanan rekaman, guard memori dan `largeHeap` untuk Studio, distribusi model Noise Reduction, dan dua bahasa. Dikirim lebih dulu ke track pengujian.
2. **Streaming Studio:** rekaman panjang diproses per potongan supaya memori tetap kecil. Tidak menahan build pengaman; bila belum siap, batas durasi dari guard dijelaskan di listing.
3. **Canvas ringkas:** Mode Latihan diganti ruang latihan modular. Project terdiri dari beberapa halaman, tiap halaman berisi alat di grid (Timer, Text, PDF, Gambar, Audio, Monitoring), dengan Layout Lock, Practice Mode, preset halaman bawaan, serta Sesi yang berisi satu atau lebih Take. Masuk Production bila lolos pengujian di perangkat fisik; jika terlambat, build pengaman tetap terbit dan canvas menjadi v1.1.

Daftar pekerjaan lengkap ada di [Issues](../../issues). Fitur yang sengaja ditunda ke v1.1 dicatat di issue terkait (mis. Smart Replace, Configurable Sync, Link/Relink, Undo/Redo, pemilih bahasa di dalam aplikasi).

## Arsitektur Saat Ini (1 Core Engine → 2 Mode)

- **Shared core (`id.voca.audio.core` dan modul `:dsp`):**
  - `AudioCaptureEngine` + `MicrophoneRecordingService`: perekaman **48 kHz mono PCM 16-bit** ke `.wav` di `filesDir/recordings/` dengan Foreground Service (`FOREGROUND_SERVICE_MICROPHONE`), mendukung pause/resume; durasi dihitung dari frame PCM aktif.
  - **Modul `:dsp` (`id.voca.dsp`):** `HighPassFilter`, `SoftExpander`, `ParametricEq3Band`, `DeEsser`, `DynamicRangeCompressor`, `LoudnessNormalizer`, `PeakLimiter`, `NoiseFloorAnalyzer`, `AudioMixer`, `MossFormer2Frontend`, `PracticeAudioAnalyzer`, `StudioDspChain`, dan `WavCodec`. Pembungkus model peredam noise (`SherpaSpeechDenoiser`) ada di `:app` (`core/audio`).
  - **Noise Reduction:** jaringan saraf (neural network) yang berjalan di perangkat, bukan layanan cloud. Model (`GTCRN`, `DPDFNet Base`, `DPDFNet2 48k`, `DPDFNet8`, `MossFormer2 INT8`) diunduh sesuai kebutuhan ke `filesDir/models/` dan diverifikasi SHA-256. Pengunduhan model adalah satu-satunya penggunaan jaringan; izin `INTERNET` hanya untuk itu. Rencana distribusi dan atribusi lisensi: [#10](../../issues/10).
  - **Room (`VocaDatabase`) dan `AudioFileManager`:** data tersimpan lokal tanpa backup cloud (`allowBackup="false"` dan `dataExtractionRules` exclude-all).
- **Mode Latihan (saat ini):** preset bawaan, editor proyek dan teks, lampiran referensi (PDF, gambar, audio), timer, rekam 48 kHz, dan layar Review dengan Media3 ExoPlayer, marker, dan catatan timestamp. Akan digantikan canvas ringkas ([#1](../../issues/1), [#2](../../issues/2)).
- **Mode Record Studio:** `Rekam 48 kHz → Noise Reduction → efek studio DSP → pemutar A/B tersinkron → ekspor (.wav / .m4a lewat SAF)`.

## Alur Kerja GitHub

`main` adalah satu-satunya branch integrasi (tidak ada `develop`):

1. Satu GitHub Issue = satu branch = satu Pull Request.
2. Buat branch dari `main` terbaru dengan format `issue/<nomor-issue>-<deskripsi-singkat>`.
3. Buka Pull Request langsung ke `main` dengan `Closes #<nomor-issue>`, dan isi template PR dengan hasil pengujian yang benar-benar dijalankan.
4. CI (`:dsp:test`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleRelease`, dan `check_sherpa_16kb.sh`) harus lulus.
5. Merge memakai **Squash and Merge** setelah review.

## Keamanan Repositori

Jangan meng-commit kredensial rilis (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, service account JSON), native AAR besar (`app/libs/*.aar`), file model (`*.onnx`, `*.bin`, `*.tflite`), artefak build (`*.apk`, `*.aab`), rekaman pribadi (`*.wav`), atau folder IDE (`.idea/`).

## Build dan Verifikasi Lokal

Gunakan **JDK lengkap** (bukan JRE) versi 25 seperti di CI, karena AGP memanggil `jlink`.

1. Siapkan native AAR (`sherpa-onnx-2.0.3.aar` dan `onnxruntime-android-1.28.2.aar`, diverifikasi SHA-256):

   ```bash
   ./scripts/fetch_native_aars.sh
   ```

2. Jalankan pemeriksaan baseline (sama dengan CI):

   ```bash
   ./gradlew :dsp:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
   ./scripts/check_sherpa_16kb.sh
   ```

3. Untuk `.aab` yang ditandatangani, salin `keystore.properties.example` menjadi `keystore.properties` (jangan di-commit), isi kredensial upload keystore lokal, lalu:

   ```bash
   ./gradlew bundleRelease
   ```
