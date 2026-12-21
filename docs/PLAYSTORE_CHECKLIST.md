# Checklist Kesiapan Publikasi Google Play Store — VOCA

> Referensi lengkap dan kebijakan snapshot: [VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md).
> **Target Proyek (`D-010`):** Publikasi pada track **Production** Google Play Store (bukan sekadar menghasilkan `.aab`).

## 1. Akun Play Console dan jalur testing (`D-016`)
- [x] Akun yang diundang ke aplikasi boleh mengunggah ke Internal testing dan mengirim rilis Production. Production dikirim 20 Des 2026 dan terlihat tayang 21 Des 2026.
- [ ] Jenis dan tanggal pembuatan akun tercatat dari Detail akun. Tidak lagi menghalangi: Production tayang tanpa uji tertutup (syarat 12 tester × 14 hari untuk akun personal setelah 13 November 2023).
- [x] `applicationId` `app.project.kel2` (`D-013`) cocok dengan aplikasi di Play Console (AAB 1.0.0 diterima dan terpasang dari Play).
- [x] Build `.aab` diuji lewat `bundletool` (`validate`, ukuran, alignment 16 KB) dan lewat track Internal testing di satu HP fisik (Infinix, Android 16). HP lain belum diuji.

## 2. Kepatuhan Teknis Android 16 (API 36)
- [ ] `compileSdk = 36` dan `targetSdk = 36` (AGP minimal 8.9.1; matriks AGP/Gradle/JDK/Kotlin/Compose/KSP terkunci dan lolos CI).
- [ ] **Edge-to-Edge Penuh:** `enableEdgeToEdge()` aktif dan seluruh layar Jetpack Compose menangani `WindowInsets` (`systemBars`, `displayCutout`, `ime`).
- [x] **Predictive Back:** `android:enableOnBackInvokedCallback="true"` aktif dan dialog konfirmasi saat merekam memakai `BackHandler`. Dicoba di emulator (API 37.2): back dari tab non-awal kembali ke Latihan, back dari layar awal keluar ke launcher, back saat merekam memunculkan dialog. Belum dicoba di perangkat fisik dan belum semua rute dilihat animasinya satu per satu.
- [ ] **Transisi fade dan layar daftar (D-066):** fade-through untuk semua layar dan tanpa nilai awal palsu di layar daftar. Di HP (build debug): kedip kartu "belum ada project" hilang dan jank versi lama turun separuh, tetapi jank versi Google tidak membaik (Practice 3,4% ke 3,3%, History 3,0% ke 4,4%). Belum dicek: keadaan nol project, tema Paper, bahasa Indonesia, predictive back secara visual, dan build release. Baseline Profile ditunda ke 1.0.1.
- [ ] **Izin Mikrofon & FGS:** `RECORD_AUDIO` disertai penjelasan (*rationale*) + pintasan ke Pengaturan; `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MICROPHONE` terkonfigurasi dengan notifikasi aktif dan hanya dimulai dari Activity yang terlihat.
- [ ] **Izin Notifikasi (`POST_NOTIFICATIONS`):** Diminta secara kontekstual (API 33+); penolakan izin notifikasi **tidak** memblokir perekaman/FGS.
- [x] **Adaptive Icon & Splash Screen:** logo final piringan hitam menggantikan aset stok. Foreground dan monochrome berupa vector drawable, splash memakai latar `#17140F` di mode terang dan gelap. Terlihat benar di HP Infinix (HiOS) pada cold start mode sistem terang dan gelap. Belum diperiksa: Themed Icons Android 13+ di launcher stok, mask lingkaran dan squircle di launcher lain, dan splash di Android 12 ke bawah.
- [x] **R8 aktif di release** (`optimization { enable = true }`): dex menyusut ke satu `classes.dex` 5,0 MB, nama kelas diobfuskasi, resource shrinking berjalan. Rincian dan batas uji ada di [catatan verifikasi #13](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md#catatan-verifikasi-13-r8-dan-16-kb).
- [ ] **`mapping.txt` disimpan per rilis** dan log debug dipastikan hilang dari build release (disimpan sebagai artifact CI di #14).
- [x] **Kompatibilitas 16 KB (APK release):** semua `.so` di APK debug dan release lolos alignment ELF 16 KB dan `zipalign -P 16`, dan build release berjalan di emulator 16 KB (`PAGE_SIZE` 16384).
- [x] **Kompatibilitas 16 KB (AAB per ABI):** 28 `.so` di `.aab` hasil `bundleRelease` lolos alignment ELF 16 KB dan split APK arm64 lolos `zipalign -P 16`. Ukuran: `.aab` 58,5 MB, unduhan sekitar 14 sampai 17 MB per ABI ([catatan verifikasi #16](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md#catatan-verifikasi-16-ukuran-aab-dan-kebijakan-konten-ai)).

## 3. Privasi, Backup & Data Safety
- [ ] **Kebijakan Backup (`D-009`):** `backup_rules.xml` (Android 11 ke bawah) dan `data_extraction_rules.xml` (Android 12+) mencakup audio (`recordings/`), model (`models/`), DAN database Room (project, sesi, catatan) sesuai keputusan cloud backup vs device-to-device transfer, serta telah diuji.
- [x] **Audit merged manifest:** izin, komponen yang diekspor, dan tipe foreground service diperiksa otomatis oleh `scripts/check_manifest.sh` di CI (hasil di [catatan verifikasi #14](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md#catatan-verifikasi-14-signing-ci-dan-manifest)). Tidak ada izin storage eksternal, lokasi, atau kontak.
- [x] **Audit SDK dan aliran data:** dependensi runtime hanya AndroidX, Compose, Room, Media3, Kotlin, modul `:dsp`, dan `sherpa-onnx.aar` lokal; tidak ada Firebase, Play Services, iklan, atau analytics. `INTERNET` hanya untuk mengunduh model Noise Reduction. Hasilnya ada di [draf jawaban Play Console](PLAY_CONSOLE_ANSWERS.md).
- [x] **Privacy Policy Publik:** teks dwibahasa ([docs/PRIVACY_POLICY.md](PRIVACY_POLICY.md)) terbit lewat GitHub Pages (`main`, `/docs`), bisa dibuka publik, dan terpasang di Play Console. Tautan dari dalam aplikasi belum dicek.
- [x] **Form Data Safety & Content Rating (IARC):** diisi dan dikirim di Play Console pada 20 Des 2026 dari draf [PLAY_CONSOLE_ANSWERS.md](PLAY_CONSOLE_ANSWERS.md). Hasil rating dari Google belum dicek.

## 4. Aset Store Listing (`docs/store-assets/`) & Bukti Publikasi
- [x] Judul, *Short Description*, dan *Full Description* dalam Indonesia dan English diisi dari `docs/store-assets/listing-id.md` dan `listing-en.md`.
- [x] App Icon 512×512, Feature Graphic 1024×500, dan lima screenshot HP ada di `docs/store-assets/` dan sudah diunggah.
- [x] Bukti publikasi Production tersimpan: URL listing (https://play.google.com/store/apps/details?id=app.project.kel2), `versionCode` 1 / `versionName` 1.0.0, tanggal submit 20 Des 2026 dan terlihat tayang 21 Des 2026, SHA-256 `.aab`, dan `mapping` (tertanam di AAB) tercatat di vault.
