# Checklist Kesiapan Publikasi Google Play Store — VOCA

> Referensi lengkap dan kebijakan snapshot: [VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md).
> **Target Proyek (`D-010`):** Publikasi pada track **Production** Google Play Store (bukan sekadar menghasilkan `.aab`).

## 1. Akun Play Console dan jalur testing (`D-016`)
- [ ] Akun kami boleh mengunggah dan merilis (aplikasi dibuat akun kampus, akun kami diundang).
- [ ] Jenis dan tanggal pembuatan akun tercatat dari Detail akun. Syarat 12 tester × 14 hari hanya berlaku untuk akun personal yang dibuat setelah 13 November 2023.
- [ ] `applicationId` `app.project.kel2` (`D-013`) cocok dengan aplikasi di Play Console.
- [ ] Build `.aab` diuji lewat `bundletool` di perangkat fisik dan lewat track Internal testing.

## 2. Kepatuhan Teknis Android 16 (API 36)
- [ ] `compileSdk = 36` dan `targetSdk = 36` (AGP minimal 8.9.1; matriks AGP/Gradle/JDK/Kotlin/Compose/KSP terkunci dan lolos CI).
- [ ] **Edge-to-Edge Penuh:** `enableEdgeToEdge()` aktif dan seluruh layar Jetpack Compose menangani `WindowInsets` (`systemBars`, `displayCutout`, `ime`).
- [ ] **Predictive Back:** `android:enableOnBackInvokedCallback="true"` aktif dan dialog konfirmasi saat merekam memakai `BackHandler`.
- [ ] **Izin Mikrofon & FGS:** `RECORD_AUDIO` disertai penjelasan (*rationale*) + pintasan ke Pengaturan; `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MICROPHONE` terkonfigurasi dengan notifikasi aktif dan hanya dimulai dari Activity yang terlihat.
- [ ] **Izin Notifikasi (`POST_NOTIFICATIONS`):** Diminta secara kontekstual (API 33+); penolakan izin notifikasi **tidak** memblokir perekaman/FGS.
- [ ] **Adaptive Icon & Splash Screen:** Tersedia layer *foreground*, *background*, *monochrome* (Themed Icons) + AndroidX Core SplashScreen API.
- [x] **R8 aktif di release** (`optimization { enable = true }`): dex menyusut ke satu `classes.dex` 5,0 MB, nama kelas diobfuskasi, resource shrinking berjalan. Rincian dan batas uji ada di [catatan verifikasi #13](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md#catatan-verifikasi-13-r8-dan-16-kb).
- [ ] **`mapping.txt` disimpan per rilis** dan log debug dipastikan hilang dari build release (disimpan sebagai artifact CI di #14).
- [x] **Kompatibilitas 16 KB (APK release):** semua `.so` di APK debug dan release lolos alignment ELF 16 KB dan `zipalign -P 16`, dan build release berjalan di emulator 16 KB (`PAGE_SIZE` 16384).
- [x] **Kompatibilitas 16 KB (AAB per ABI):** 28 `.so` di `.aab` hasil `bundleRelease` lolos alignment ELF 16 KB dan split APK arm64 lolos `zipalign -P 16`. Ukuran: `.aab` 58,5 MB, unduhan sekitar 14 sampai 17 MB per ABI ([catatan verifikasi #16](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md#catatan-verifikasi-16-ukuran-aab-dan-kebijakan-konten-ai)).

## 3. Privasi, Backup & Data Safety
- [ ] **Kebijakan Backup (`D-009`):** `backup_rules.xml` (Android 11 ke bawah) dan `data_extraction_rules.xml` (Android 12+) mencakup audio (`recordings/`), model (`models/`), DAN database Room (project, sesi, catatan) sesuai keputusan cloud backup vs device-to-device transfer, serta telah diuji.
- [x] **Audit merged manifest:** izin, komponen yang diekspor, dan tipe foreground service diperiksa otomatis oleh `scripts/check_manifest.sh` di CI (hasil di [catatan verifikasi #14](../VOCA-Vault/05-Release/01-Checklist-Rilis-Play-Store.md#catatan-verifikasi-14-signing-ci-dan-manifest)). Tidak ada izin storage eksternal, lokasi, atau kontak.
- [ ] **Audit SDK dan aliran data:** `INTERNET` hanya untuk mengunduh paket Peredam Noise dan dijelaskan di privacy policy; SDK pihak ketiga ditinjau untuk Data Safety (#15).
- [ ] **Privacy Policy Publik:** Aktif pada URL HTTPS publik tanpa login (ID & EN), dapat diakses dari dalam aplikasi dan Play Console, serta 100% selaras dengan hasil audit implementasi final.
- [ ] **Form Data Safety & Content Rating (IARC):** Diisi berdasarkan audit aliran data aktual kode dan seluruh SDK; target audience sesuai pengguna sasaran.

## 4. Aset Store Listing (`docs/store-assets/`) & Bukti Publikasi
- [ ] Judul aplikasi (maks. 30 karakter), *Short Description* (maks. 80 karakter), *Full Description* (maks. 4.000 karakter) — hanya mencantumkan fitur yang benar-benar tersedia dan tervalidasi pada build Production.
- [ ] App Icon 512×512 px (PNG 32-bit), Feature Graphic 1024×500 px, dan 4–6 screenshot asli rasio 9:16.
- [ ] Bukti publikasi Production tersimpan: URL listing publik Google Play, `versionCode`/`versionName`, tanggal submit & rollout, SHA-256 `.aab`, dan `mapping.txt`.
