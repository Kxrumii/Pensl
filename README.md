<div align="center">

<img src="docs/store-assets/logo/voca-mark-studio.svg" width="120" alt="Logo VOCA: piringan hitam yang dilihat miring seperti lubang hitam, dengan titik rekam merah di tengah" />

# VOCA

**Rekam suara jernih dan berlatih bicara, semuanya di perangkat.**

[![CI](https://github.com/Kxrumii/VOCA/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/Kxrumii/VOCA/actions/workflows/android-ci.yml)
![Versi](https://img.shields.io/badge/versi-1.0.0-F5A524)
![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26)-3DDC84?logo=android&logoColor=white)
![Target SDK](https://img.shields.io/badge/target_SDK-36-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)
![Offline](https://img.shields.io/badge/offline-tanpa_akun_dan_iklan-1F5F5B)
![Bahasa](https://img.shields.io/badge/bahasa-Indonesia_%C2%B7_English-AE3A19)
![Google Play](https://img.shields.io/badge/Google_Play-segera-414141?logo=googleplay&logoColor=white)

[Tampilan](#tampilan) · [Fitur](#fitur) · [Privasi dan batas](#privasi-dan-batas) · [Arsitektur](#arsitektur) · [Build lokal](#build-lokal) · [Kontribusi](#kontribusi) · [Dokumentasi](#dokumentasi) · [Tim](#tim-dan-hak-cipta)

</div>

> [!NOTE]
> VOCA 1.0.0 sudah lengkap dan sedang menjalani pengujian akhir. Rilis ke Google Play menyusul, target Production paling lambat 8 Januari 2027. Catatan rilis ada di [docs/RELEASE_NOTES_1.0.0.md](docs/RELEASE_NOTES_1.0.0.md).

---

## Tentang VOCA

VOCA adalah aplikasi Android native untuk merekam, membersihkan, dan melatih suara. Satu mesin audio dipakai dua cara kerja:

- **Rekam cepat:** tekan satu tombol, rekam, lalu perbaiki suaranya dan ekspor.
- **Latihan:** project berisi halaman dengan timer, naskah, PDF, gambar, dan referensi audio, lalu rekam beberapa take dan tinjau hasilnya.

Rekaman diproses di HP sendiri. Tidak ada akun, tidak ada iklan, dan tidak ada server.

## Tampilan

<table>
  <tr>
    <td align="center"><img src="docs/assets/readme/home.webp" width="260" alt="Layar Home: tombol Rekam besar, lanjutkan project terakhir, serta baris Practice dan History" /></td>
    <td align="center"><img src="docs/assets/readme/noise-reduction.webp" width="260" alt="Pengaturan Noise Reduction: daftar model beserta ukuran dan karakternya" /></td>
  </tr>
  <tr>
    <td align="center"><sub>Home: Rekam jadi tombol utama, sisanya satu ketukan dari sini.</sub></td>
    <td align="center"><sub>Noise Reduction: pilih model sesuai kebutuhan.</sub></td>
  </tr>
</table>

<sub>Tangkapan layar diambil dari HP fisik dengan tema Studio. Tema Paper (terang) tersedia di Settings, bagian Appearance.</sub>

## Fitur

**Rekam**
- Rekam 48 kHz mono, dengan jeda dan lanjut. Rekaman tetap berjalan saat layar terkunci lewat foreground service.
- Rekaman yang terputus (aplikasi tertutup atau HP mati) bisa dipulihkan.

**Perbaiki suara**
- **Noise Reduction** dengan lima model yang berjalan di perangkat, dipilih sesuai kebutuhan (lihat [Model](#model-noise-reduction)).
- Rantai efek studio: high-pass, expander, EQ 3 band, de-esser, kompresor, normalisasi loudness, dan limiter, dengan preset natural, podcast, dan voiceover.
- Bandingkan sebelum dan sesudah, lalu ekspor ke WAV atau M4A ke folder yang dipilih sendiri.
- Pemrosesan panjang berjalan di latar belakang dengan notifikasi progres, dan hasilnya disimpan sebagai cache supaya tidak diproses ulang.

**Latihan**
- Project dengan beberapa halaman. Tiap halaman berisi alat di grid: timer, teks, PDF, gambar, audio, dan monitoring.
- Preset halaman bawaan untuk presentasi, voice acting, dan menyanyi.
- Beberapa take per sesi, marker dan catatan timestamp, serta layar Review dengan pemutar dan gelombang suara.

**Lainnya**
- Riwayat gabungan rekaman dan sesi latihan, dengan pencarian dan filter.
- Tema Studio (gelap) dan Paper (terang), mengikuti pengaturan atau dipilih manual.
- Bahasa Indonesia dan English, mengikuti bahasa sistem.

## Privasi dan batas

- Tanpa akun, tanpa iklan, dan tanpa pengumpulan data. Rekaman, naskah, dan catatan hanya ada di perangkat, dan cadangan cloud dimatikan (`allowBackup="false"`).
- Internet hanya dipakai untuk mengunduh model Noise Reduction, dan unduhan itu opsional. Model diverifikasi SHA-256 sebelum dipakai.
- Izin yang dipakai: mikrofon, notifikasi (progres rekam dan pemrosesan), dan jaringan (unduh model). Kebijakan lengkap: [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md).
- Hasil Noise Reduction bergantung pada rekaman asli. Suara latar yang sangat keras mungkin tidak hilang sepenuhnya, dan model yang berbeda memberi karakter yang berbeda.
- Pengujian fisik baru di satu HP (Infinix, HiOS). Tablet, layar besar, dan perangkat non-Transsion belum diuji. Tampilan landscape dikunci ke portrait di HP untuk v1.0.

## Arsitektur

```text
Rekam 48 kHz ──► Noise Reduction ──► Rantai DSP ──► Pemutar A/B ──► Ekspor
 (foreground      (model ONNX di     (EQ, kompresor,  (sebelum dan     (WAV / M4A,
  service)         perangkat)         limiter, dst.)   sesudah)         lewat SAF)
```

| Modul | Isi |
| --- | --- |
| `:app` | UI Jetpack Compose (Material 3), navigasi, Room, repository, perekaman, pemrosesan, dan pembungkus model (`SherpaSpeechDenoiser`) |
| `:dsp` | Rantai DSP murni Kotlin yang bisa dites tanpa Android: filter, expander, EQ, de-esser, kompresor, normalisasi loudness, limiter, penganalisis noise floor, dan codec WAV |

Tech stack: Kotlin 2.2.10, Jetpack Compose (BOM 2026.06.01) dengan Material 3, Navigation Compose 2.9, Room 2.8, Media3 1.11, dan sherpa-onnx dengan ONNX Runtime untuk inferensi.

### Model Noise Reduction

Model diunduh sesuai kebutuhan ke penyimpanan aplikasi dan dihosting di [GitHub Release `models-v1`](https://github.com/Kxrumii/VOCA/releases/tag/models-v1) beserta teks lisensinya.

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

Tim Pengembang VOCA, LABKOMIF UIN Bandung. Hak cipta ada pada tim, dan lisensi untuk penggunaan ulang belum ditetapkan.

Kredit pihak ketiga: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0) dan [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT) sebagai mesin inferensi. Model [GTCRN](https://github.com/Xiaobin-Rong/gtcrn) (MIT), [DPDFNet](https://github.com/ceva-ip/DPDFNet) (Apache-2.0), dan [MossFormer2](https://github.com/modelscope/ClearerVoice-Studio) (Apache-2.0) dipakai sesuai lisensi masing-masing. Lisensi lengkap ditampilkan di layar About dan Noise Reduction di dalam aplikasi.
