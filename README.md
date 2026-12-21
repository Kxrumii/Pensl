<div align="center">

<img src="docs/store-assets/logo/voca-mark-studio.svg" width="120" alt="Logo VOCA: piringan hitam yang dilihat miring seperti lubang hitam, dengan titik rekam merah di tengah" />

# VOCA

**Aplikasi Android buat rekam suara, bersihin noise, dan latihan bicara. Semua jalan di HP, tanpa internet.**

[![CI](https://github.com/Kxrumii/VOCA/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/Kxrumii/VOCA/actions/workflows/android-ci.yml)
![Versi](https://img.shields.io/badge/versi-1.0.0-F5A524)
![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26)-3DDC84?logo=android&logoColor=white)
![Target SDK](https://img.shields.io/badge/target_SDK-36-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)
![Offline](https://img.shields.io/badge/offline-tanpa_akun_dan_iklan-1F5F5B)
![Bahasa](https://img.shields.io/badge/bahasa-Indonesia_%C2%B7_English-AE3A19)
[![Google Play](https://img.shields.io/badge/Google_Play-tersedia-34A853?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=app.project.kel2)

[Tampilan](#tampilan) · [Fitur](#fitur) · [Privasi dan batas](#privasi-dan-batas) · [Arsitektur](#arsitektur) · [Build lokal](#build-lokal) · [Kontribusi](#kontribusi) · [Dokumentasi](#dokumentasi) · [Tim](#tim-dan-hak-cipta)

</div>

> [!NOTE]
> VOCA 1.0.0 sudah tayang di [Google Play](https://play.google.com/store/apps/details?id=app.project.kel2). Catatan rilis ada di [docs/RELEASE_NOTES_1.0.0.md](docs/RELEASE_NOTES_1.0.0.md).

---

## Tentang VOCA

VOCA punya dua cara pakai yang berbagi satu mesin audio:

- **Rekam cepat:** tekan satu tombol, rekam, lalu rapikan suaranya dan ekspor.
- **Latihan:** buat project berisi halaman dengan timer, naskah, PDF, gambar, dan audio referensi, lalu rekam beberapa take dan tinjau hasilnya.

Rekaman diproses langsung di HP. Tidak ada akun, iklan, atau server.

## Tampilan

Ada dua tema: **Studio** (gelap) dan **Paper** (terang). Keduanya bisa mengikuti pengaturan sistem atau dipilih sendiri di Settings.

<table>
  <tr>
    <td align="center"><img src="docs/assets/readme/home-studio.webp" width="240" alt="Home tema Studio: tombol Rekam besar, lanjutkan project terakhir, serta baris Practice dan History" /></td>
    <td align="center"><img src="docs/assets/readme/home-paper.webp" width="240" alt="Home tema Paper dengan susunan yang sama di latar kertas terang" /></td>
    <td align="center"><img src="docs/assets/readme/noise-reduction-studio.webp" width="240" alt="Pengaturan Noise Reduction tema Studio: daftar model beserta ukuran dan karakternya" /></td>
    <td align="center"><img src="docs/assets/readme/noise-reduction-paper.webp" width="240" alt="Pengaturan Noise Reduction tema Paper" /></td>
  </tr>
  <tr>
    <td align="center"><sub>Home, Studio</sub></td>
    <td align="center"><sub>Home, Paper</sub></td>
    <td align="center"><sub>Noise Reduction, Studio</sub></td>
    <td align="center"><sub>Noise Reduction, Paper</sub></td>
  </tr>
</table>

<sub>Tangkapan layar diambil dari HP asli.</sub>

## Fitur

**Rekam**
- Rekam 48 kHz mono, bisa dijeda dan dilanjut. Rekaman tetap jalan walau layar terkunci (lewat foreground service).
- Rekaman yang terputus karena aplikasi tertutup atau HP mati bisa dipulihkan.
- Ada peringatan kalau mikrofon dibisukan.

**Bersihin suara**
- **Noise Reduction** dengan lima model yang jalan di HP. Pilih sesuai kebutuhan (lihat [Model](#model-noise-reduction)).
- Efek studio: high-pass, expander, EQ 3 band, de-esser, kompresor, normalisasi loudness, dan limiter, dengan preset natural, podcast, dan voiceover.
- Bandingkan sebelum dan sesudah, lalu ekspor ke WAV atau M4A ke folder yang dipilih sendiri.
- Rekaman panjang diproses di latar belakang dengan notifikasi progres. Hasilnya disimpan sebagai cache supaya tidak diproses ulang.

**Latihan**
- Project dengan beberapa halaman. Tiap halaman berisi alat di grid: timer, teks, PDF, gambar, audio, dan monitoring.
- Preset halaman bawaan untuk presentasi, voice acting, dan menyanyi.
- Beberapa take per sesi, marker dengan catatan, dan layar Review dengan pemutar serta gelombang suara.

**Lainnya**
- History gabungan rekaman dan sesi latihan, bisa dicari dan difilter.
- Tema Studio dan Paper.
- Bahasa Indonesia dan English, mengikuti bahasa sistem.

## Privasi dan batas

- Tanpa akun, iklan, atau pengumpulan data. Rekaman, naskah, dan catatan cuma ada di HP, dan cadangan cloud dimatikan (`allowBackup="false"`).
- Internet cuma dipakai buat mengunduh model Noise Reduction, itu pun opsional. Model dicek SHA-256 sebelum dipakai.
- Izin yang dipakai: mikrofon, notifikasi (progres rekam dan pemrosesan), dan jaringan (unduh model). Kebijakan lengkap: [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md).
- Hasil Noise Reduction tergantung rekaman aslinya. Suara latar yang sangat keras bisa tidak hilang sepenuhnya, dan tiap model punya karakter sendiri.
- Baru diuji di satu HP (Infinix, HiOS). Tablet, layar besar, dan HP merek lain belum dicoba. Tampilan landscape dikunci ke portrait di HP untuk v1.0.

## Arsitektur

```text
Rekam 48 kHz ──► Noise Reduction ──► Rantai DSP ──► Pemutar A/B ──► Ekspor
 (foreground      (model ONNX        (EQ, kompresor,  (sebelum dan     (WAV / M4A,
  service)         di HP)             limiter, dst.)   sesudah)         lewat SAF)
```

| Modul | Isi |
| --- | --- |
| `:app` | UI Jetpack Compose (Material 3), navigasi, Room, repository, perekaman, pemrosesan, dan pembungkus model (`SherpaSpeechDenoiser`) |
| `:dsp` | Rantai DSP murni Kotlin yang bisa dites tanpa Android: filter, expander, EQ, de-esser, kompresor, normalisasi loudness, limiter, penganalisis noise floor, dan codec WAV |

Tech stack: Kotlin 2.2.10, Jetpack Compose (BOM 2026.06.01) dengan Material 3, Navigation Compose 2.9, Room 2.8, Media3 1.11, dan sherpa-onnx dengan ONNX Runtime untuk inferensi.

### Model Noise Reduction

Model diunduh sekali ke penyimpanan aplikasi. File-nya dihosting di [GitHub Release `models-v1`](https://github.com/Kxrumii/VOCA/releases/tag/models-v1) bersama teks lisensinya.

| Model | Ukuran | Karakter | Lisensi |
| --- | --- | --- | --- |
| GTCRN | 0,5 MB | Sangat cepat, cocok untuk noise yang stabil | MIT |
| DPDFNet Base | 8,4 MB | Cepat, distorsi vokal rendah | Apache-2.0 |
| DPDFNet2 48k | 10,1 MB | Detail vokal paling jernih | Apache-2.0 |
| DPDFNet8 (bawaan) | 13,9 MB | Vokal paling bulat dan halus | Apache-2.0 |
| MossFormer2 INT8 | 94,3 MB | Kuat untuk noise keras, butuh RAM 6 GB ke atas | Apache-2.0 |

## Build lokal

Gunakan **JDK lengkap** (bukan JRE) versi 25 seperti di CI, karena Android Gradle Plugin memanggil `jlink`.

1. Siapkan native library (`sherpa-onnx` dan `onnxruntime`, diverifikasi SHA-256):

   ```bash
   ./scripts/fetch_native_aars.sh
   ```

2. Jalankan pemeriksaan yang sama dengan CI:

   ```bash
   ./gradlew :dsp:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
   ./scripts/check_sherpa_16kb.sh
   ```

3. Untuk `.aab` bertanda tangan, salin `keystore.properties.example` menjadi `keystore.properties` (jangan di-commit), isi kredensial upload keystore lokal, lalu:

   ```bash
   ./gradlew bundleRelease
   ```

## Kontribusi

`main` adalah satu-satunya branch integrasi.

1. Satu GitHub Issue = satu branch = satu Pull Request.
2. Buat branch dari `main` terbaru dengan format `issue/<nomor-issue>-<deskripsi-singkat>`.
3. Buka Pull Request langsung ke `main` dengan `Closes #<nomor-issue>`, dan isi template PR dengan hasil pengujian yang benar-benar dijalankan.
4. CI (`:dsp:test`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleRelease`, dan `check_sherpa_16kb.sh`) harus lulus.
5. Merge memakai **Squash and Merge** setelah review.

Jangan meng-commit kredensial rilis (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, service account JSON), native AAR besar (`app/libs/*.aar`), file model (`*.onnx`, `*.bin`, `*.tflite`), artefak build (`*.apk`, `*.aab`), rekaman pribadi (`*.wav`), atau folder IDE (`.idea/`).

## Dokumentasi

| Dokumen | Isi |
| --- | --- |
| [Kebijakan privasi](docs/PRIVACY_POLICY.md) | Data yang disimpan, izin, dan unduhan model |
| [Catatan rilis 1.0.0](docs/RELEASE_NOTES_1.0.0.md) | Isi rilis, batas, dan hasil uji |
| [Checklist rilis Play Store](docs/PLAYSTORE_CHECKLIST.md) | Status persiapan rilis dan batas verifikasi |
| [Listing Play Store](docs/store-assets/listing-id.md) | Teks listing (Indonesia dan [English](docs/store-assets/listing-en.md)) |
| [Logo dan ikon](docs/store-assets/logo/README.md) | Master SVG dan alasan pemilihan logo |
| [VOCA-Vault](VOCA-Vault/README.md) | Basis pengetahuan proyek: visi, [scope v1](VOCA-Vault/01-Product/02-Scope-v1.md), arsitektur, [Decision Log](VOCA-Vault/06-Project-Management/02-Decision-Log.md), dan checklist uji |

## Tim dan hak cipta

Dikerjakan oleh tim kecil beranggotakan tiga orang. Hak cipta ada di tim, dan lisensi untuk dipakai ulang belum ditetapkan.

Kredit pihak ketiga: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0) dan [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT) sebagai mesin inferensi. Model [GTCRN](https://github.com/Xiaobin-Rong/gtcrn) (MIT), [DPDFNet](https://github.com/ceva-ip/DPDFNet) (Apache-2.0), dan [MossFormer2](https://github.com/modelscope/ClearerVoice-Studio) (Apache-2.0) dipakai sesuai lisensi masing-masing. Lisensi lengkapnya ada di layar About dan Noise Reduction di dalam aplikasi.
