# Checklist Kesiapan Publikasi Google Play Store — VOCA

> Referensi lengkap dan kebijakan snapshot: [VOCA-Vault/05-Release/01-Checklist-Rilis-dan-Closed-Testing.md](../VOCA-Vault/05-Release/01-Checklist-Rilis-dan-Closed-Testing.md).
> **Target Proyek (`D-010`):** Publikasi pada track **Production** Google Play Store (bukan sekadar menghasilkan `.aab`).

## 1. Status Akun Play Console & Jalur Testing (`D-016`)
- [ ] Jenis akun Play Console (Personal / Organization) dan tanggal pembuatan akun tercatat.
- [ ] Status kewajiban *Closed Testing* diverifikasi langsung di Play Console (aturan minimal 12 tester *opted-in* kontinu 14 hari berlaku untuk akun personal yang dibuat setelah 13 November 2023).
- [ ] Package name (`applicationId` — `D-013`) final, unik di Play Store, dan tidak memakai prefix `com.android.*` atau `com.example.*`.
- [ ] Build `.aab` telah diuji lewat `bundletool` pada perangkat fisik dan melalui track *Internal Testing* / track testing yang disyaratkan akun.

## 2. Kepatuhan Teknis Android 16 (API 36)
- [ ] `compileSdk = 36` dan `targetSdk = 36` (AGP minimal 8.9.1; matriks AGP/Gradle/JDK/Kotlin/Compose/KSP terkunci dan lolos CI).
- [ ] **Edge-to-Edge Penuh:** `enableEdgeToEdge()` aktif dan seluruh layar Jetpack Compose menangani `WindowInsets` (`systemBars`, `displayCutout`, `ime`).
- [ ] **Predictive Back:** `android:enableOnBackInvokedCallback="true"` aktif dan dialog konfirmasi saat merekam memakai `BackHandler`.
- [ ] **Izin Mikrofon & FGS:** `RECORD_AUDIO` disertai penjelasan (*rationale*) + pintasan ke Pengaturan; `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MICROPHONE` terkonfigurasi dengan notifikasi aktif dan hanya dimulai dari Activity yang terlihat.
- [ ] **Izin Notifikasi (`POST_NOTIFICATIONS`):** Diminta secara kontekstual (API 33+); penolakan izin notifikasi **tidak** memblokir perekaman/FGS.
- [ ] **Adaptive Icon & Splash Screen:** Tersedia layer *foreground*, *background*, *monochrome* (Themed Icons) + AndroidX Core SplashScreen API.
- [ ] **R8 / ProGuard:** Build release `.aab` mengaktifkan `isMinifyEnabled = true` & `isShrinkResources = true`, menonaktifkan log debug, dan menyimpan `mapping.txt`.
- [ ] **Kompatibilitas 16 KB Page Size (Kritis):** Seluruh pustaka native (`.so`, terutama `sherpa-onnx` bila STT lolos PoC) di dalam `.aab` lolos pemeriksaan alignment 16 KB ELF page size di APK Analyzer dan diuji pada environment 16 KB.

## 3. Privasi, Backup & Data Safety
- [ ] **Kebijakan Backup (`D-009`):** `backup_rules.xml` (Android 11 ke bawah) dan `data_extraction_rules.xml` (Android 12+) mencakup audio (`recordings/`), model (`models/`), DAN database Room (transkrip/catatan) sesuai keputusan cloud backup vs device-to-device transfer, serta telah diuji.
- [ ] **Audit Merged Manifest & SDK:** Tidak ada izin storage eksternal/lokasi/kontak yang tidak relevan; izin `INTERNET` hanya ada bila memakai in-app downloader model STT dan didokumentasikan secara transparan.
- [ ] **Privacy Policy Publik:** Aktif pada URL HTTPS publik tanpa login (ID & EN), dapat diakses dari dalam aplikasi dan Play Console, serta 100% selaras dengan hasil audit implementasi final.
- [ ] **Form Data Safety & Content Rating (IARC):** Diisi berdasarkan audit aliran data aktual kode dan seluruh SDK; target audience sesuai pengguna sasaran.

## 4. Aset Store Listing (`docs/store-assets/`) & Bukti Publikasi
- [ ] Judul aplikasi (maks. 30 karakter), *Short Description* (maks. 80 karakter), *Full Description* (maks. 4.000 karakter) — hanya mencantumkan fitur yang benar-benar tersedia dan tervalidasi pada build Production.
- [ ] App Icon 512×512 px (PNG 32-bit), Feature Graphic 1024×500 px, dan 4–6 screenshot asli rasio 9:16.
- [ ] Bukti publikasi Production tersimpan: URL listing publik Google Play, `versionCode`/`versionName`, tanggal submit & rollout, SHA-256 `.aab`, dan `mapping.txt`.
