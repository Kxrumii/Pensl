# VOCA — Studio Vokal & Pelatih Presentasi Audio Lokal (`app.project.kel2`)

Aplikasi Android native berbasis **Kotlin** dan **Jetpack Compose (Material 3)** yang menggabungkan fondasi latihan terstruktur **VOCA** dengan mesin pemrosesan audio & AI Denoiser offline **RECO** dalam satu aplikasi terpadu dengan **2 Mode Utama**: **Mode Latihan** dan **Mode Record Studio**.

> **Target Rilis (`D-010`):** Publikasi pada track **Production** Google Play Store (`app.project.kel2`, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, Java `17`).  
> **Kebijakan Privasi:** Lihat [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) dan [docs/PLAYSTORE_CHECKLIST.md](docs/PLAYSTORE_CHECKLIST.md).

## Tim Pengembang
Tim Pengembang VOCA — LABKOMIF UIN Bandung.

## Arsitektur Terpadu (1 Core Engine → 2 Mode Utama)

- **Shared Core (`id.voca.audio.core` & modul `:dsp`):**
  - `AudioCaptureEngine` + `MicrophoneRecordingService`: perekaman **48 kHz mono PCM 16-bit → `.wav`** di `filesDir/recordings/` dengan `FOREGROUND_SERVICE_MICROPHONE`, dukungan *pause/resume*, serta penghitungan durasi berbasis frame PCM aktif.
  - **Modul `:dsp` (`id.voca.dsp`):** `HighPassFilter`, Auto Pre-Gain Staging (`-20 LUFS`), `SoftExpander`, `ParametricEq3Band` (`NATURAL_CLEAN`, `PODCAST_WARM`, `VOICEOVER_CRISP`), `DeEsser`, `DynamicRangeCompressor`, `LoudnessNormalizer` (`-16 LUFS`), `PeakLimiter` (`-1.0 dBFS`), `NoiseFloorAnalyzer`, `AudioMixer`, `MossFormer2Frontend`, dan `PracticeAudioAnalyzer`.
  - **AI Denoiser Offline & Model Manager On-Demand:** 5 model `.onnx` terverifikasi SHA-256 yang diunduh on-demand ke `filesDir/models/` (`GTCRN`, `DPDFNet Base`, `DPDFNet2 48k`, `DPDFNet8`, `MossFormer2 INT8`) disertai dialog peringatan perangkat untuk model berat.
  - **Room Database (`VocaDatabase`) & `AudioFileManager`:** menyimpan `PracticePresetEntity`, `ProjectEntity`, `RecordingSessionEntity`, `TimelineMarkerEntity`, dan `DownloadedModelEntity` secara lokal tanpa backup cloud/transfer (`allowBackup="false"` & *exclude-all* `dataExtractionRules`).
- **Mode 1 — Latihan:** preset bawaan (*Presentasi*, *Voice Acting*, *Menyanyi*) & *Custom User Preset*, editor proyek & teks, lampiran referensi privat (**PDF**, **Gambar**, **Audio**), timer berwarna, rekam 48 kHz sambil latihan, dan layar Review (`Media3 ExoPlayer` dengan Audio Focus & kontrol kecepatan putar, waveform interaktif + marker, catatan timestamp, serta tombol **Buka di Studio Record**).
- **Mode 2 — Record Studio:** alur `Rekam 48 kHz → AI Denoiser Offline → Efek Studio DSP → Synced A/B Player → Export (.wav / .m4a via SAF)`.

## Alur Kerja GitHub (`D-017`)
Repositori ini menggunakan **`main` sebagai satu-satunya branch integrasi** (**tidak ada branch `develop`**):
1. **Satu GitHub Issue = satu branch = satu Pull Request.**
2. Buat branch dari `main` terbaru dengan format `issue/<nomor-issue>-<deskripsi-singkat>`.
3. Buka Pull Request **langsung ke `main`** dengan menyertakan `Closes #<nomor-issue>`.
4. Pastikan review dan seluruh required CI checks (`:dsp:test`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, dan `check_sherpa_16kb.sh`) lulus.
5. Hanya project owner yang melakukan merge akhir ke `main` menggunakan **Squash and Merge**.

## Keamanan Repositori
Jangan pernah meng-commit kredensial rilis (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, service account JSON), native binary AAR besar (`app/libs/*.aar`), file model AI (`*.onnx`, `*.bin`, `*.tflite`), artefak build (`*.apk`, `*.aab`), atau rekaman audio pribadi (`*.wav`).

## Cara Build & Verifikasi Lokal
1. Clone repositori dan siapkan native AAR (`sherpa-onnx-2.0.3.aar` & `onnxruntime-android-1.28.2.aar`, terverifikasi SHA-256):
   ```bash
   ./scripts/fetch_native_aars.sh
   ```
2. Jalankan pemeriksaan baseline (sesuai CI):
   ```bash
   ./gradlew :dsp:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
   ./scripts/check_sherpa_16kb.sh
   ```
3. Untuk build release `.aab` dengan R8 aktif, salin `keystore.properties.example` menjadi `keystore.properties` (jangan di-commit), isi kredensial upload keystore lokal, lalu jalankan:
   ```bash
   ./gradlew bundleRelease
   ```
