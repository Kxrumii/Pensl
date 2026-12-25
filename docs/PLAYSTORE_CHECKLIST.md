# Checklist Kesiapan Publikasi Google Play Store — Pensl 2.0.0

Checklist untuk pembaruan **Pensl 2.0.0** (sebelumnya VOCA 1.0.0) pada `applicationId = app.project.kel2`. Hanya item yang sudah terverifikasi yang dicentang.

## 1. Versi, identitas, dan akun
- [x] `applicationId = app.project.kel2`, `versionCode = 2`, `versionName = 2.0.0`.
- [x] Akun Play Console kampus sudah menerbitkan Production v1.0.0 (`versionCode = 1`).
- [x] Build debug terisolasi, unit test, lint, dan CI berjalan di branch `v2/audio-editor` (PR #118).
- [ ] Build `.aab` bertanda tangan 2.0.0 (`./gradlew :app:bundleRelease` dengan `keystore.properties` lokal) diuji lewat `bundletool validate`, ukuran per ABI, alignment 16 KB, dan `jarsigner -verify`.
- [ ] Uji build release (R8) dan upgrade dari v1.0.0 lewat track **Internal testing** di perangkat fisik.
- [ ] Deklarasi status pedagang (trader EU) diisi oleh pemilik akun di Play Console bila masih diminta.

## 2. Kepatuhan teknis Android 16 (API 36)
- [x] `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`.
- [x] Arsitektur 64-bit saja (`arm64-v8a` dan `x86_64`) agar seluruh pustaka native sejajar halaman 16 KB (`0x4000`).
- [x] Alignment 16 KB lulus pada `check_sherpa_16kb.sh` dan `check_engine_16kb.sh` (`engine-release.aar` dan `app-release-unsigned.apk`).
- [x] **Edge-to-Edge & Predictive Back:** `enableEdgeToEdge()` dan `android:enableOnBackInvokedCallback="true"` aktif; dialog input & sheet landscape telah disesuaikan terhadap `WindowInsets`/IME.
- [x] **Adaptive Icon & Splash Screen:** ikon vektor Pensl (tema Pensil terang & Kapur gelap) dan Splash Screen API aktif.
- [x] **R8 aktif di release** (`optimization { enable = true }`): `assembleRelease` tanpa tanda tangan lulus di CI beserta artifact `mapping.txt`, `usage.txt`, dan `configuration.txt`.
- [x] **Foreground service:** `MicrophoneRecordingService` (`microphone`) dan `ExportService` (`mediaProcessing|dataSync`, memanggil `startForeground` langsung ke framework di Android 15+ serta menangani `onTimeout` Android 14/15+).
- [x] **Audit merged manifest:** `scripts/check_manifest.sh` lulus di CI tanpa izin storage eksternal, lokasi, atau kontak.
- [x] **Audit dependensi & privasi:** hanya AndroidX, Compose, Room, Media3, Kotlin, `:dsp`, `:engine` C++17 (Oboe, Signalsmith, LAME 3.100), dan `sherpa-onnx`/`onnxruntime` lokal; tanpa Firebase, iklan, atau analitik.

## 3. Privasi, backup, dan lisensi
- [x] **Kebijakan backup:** `allowBackup="false"` disertai `backup_rules.xml` dan `data_extraction_rules.xml`.
- [x] **Privacy Policy publik:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md) dwibahasa diperbarui ke Pensl 2.0.0; terbit otomatis di GitHub Pages (`https://kxrumii.github.io/Pensl/PRIVACY_POLICY`) setelah PR di-merge ke `main`.
- [x] **Draf jawaban Play Console:** [PLAY_CONSOLE_ANSWERS.md](PLAY_CONSOLE_ANSWERS.md) disinkronkan ke Pensl 2.0.0 (`ExportService` dan izin terbaru).
- [x] **Kredit & lisensi di aplikasi:** notice model NR, font (SIL OFL 1.1), mesin & Salamander Grand Piano V3 (CC-BY 3.0), serta dialog LGPL LAME 3.100 tersedia di menu Tentang.
- [x] Tag `v2.0.0` dibuat di `main` (`838e6ec`) dan tautan kode sumber LGPL LAME (`.../tree/v2.0.0/engine/src/main/cpp/third_party`) sudah terverifikasi aktif.

## 4. Aset Store Listing (`docs/store-assets/`) dan rilis Play Console
- [x] Teks listing dwibahasa diperbarui: [listing-id.md](store-assets/listing-id.md) (`23/77/2476` karakter) dan [listing-en.md](store-assets/listing-en.md) (`23/75/2412` karakter).
- [x] Catatan rilis tersedia: [RELEASE_NOTES_2.0.0.md](RELEASE_NOTES_2.0.0.md).
- [x] App Icon `512×512` 32-bit RGBA PNG (`docs/store-assets/icon-512.png`).
- [x] Feature Graphic `1024×500` 24-bit RGB PNG tanpa alpha/metadata (`docs/store-assets/feature-graphic.png`).
- [x] 16 screenshot HP `1080×1920` terbaru: 8 Indonesia (`docs/store-assets/screenshots/id/`) dan 8 English (`docs/store-assets/screenshots/en/`).
- [ ] Unggah `.aab` `versionCode = 2`, listing ID/EN, ikon, feature graphic, 16 screenshot (8 ID & 8 EN), dan catatan rilis ke Play Console.
- [ ] Perbarui status deklarasi aset buatan AI (aset ikon dan feature graphic Pensl 2.0 berupa vektor Figma, bukan generatif AI) serta cek apakah Console meminta video demo FGS baru.
- [ ] Rollout Production 2.0.0 disetujui dan tayang, disertai catatan SHA-256 `.aab`.
