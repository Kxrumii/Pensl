## Ringkasan Perubahan
Jelaskan perubahan yang benar-benar dibuat dan alasannya.

- **GitHub Issue:** Closes #
- **Keputusan Terkait (opsional):** `D-0xx`
- **Target Branch:** `main` *(langsung ke `main`, Squash and Merge setelah review)*

## Acceptance Criteria yang Dipenuhi
- [ ] Kriteria 1
- [ ] Kriteria 2

## Pengujian yang Dijalankan & Hasil Aktual
> Jangan mencentang atau menulis lulus jika perintah atau pengujian belum benar-benar dijalankan. Tulis juga hasil yang tidak lulus.

- [ ] `./gradlew :dsp:test :app:testDebugUnitTest`
- [ ] `./gradlew :app:lintDebug`
- [ ] `./gradlew :app:assembleDebug`
- [ ] `./gradlew :app:assembleRelease` (wajib bila menyentuh dependency, `keepRules`, atau native library)
- [ ] `./scripts/check_sherpa_16kb.sh` (wajib bila menyentuh native library)
- [ ] Uji langsung di emulator atau perangkat fisik (sebutkan perangkat dan versi Android):

## Dampak Teknis & Privasi (isi bila relevan)
- **Database / Storage / Backup:** (skema Room berubah? migrasi? file baru di `filesDir`?)
- **Permission / FGS:**
- **Performa / Kompatibilitas (API 36 / 16 KB page size):**
- **Privasi / Data Safety:** (data baru yang dikumpulkan atau dikirim lewat jaringan?)

## Screenshot / Rekaman (wajib untuk perubahan UI)
<!-- Lampirkan screenshot atau rekaman untuk bahasa Indonesia dan English bila ada perubahan tampilan -->

## Checklist Standar Tim & Keamanan Repo
- [ ] Branch dibuat dari `main` terbaru dengan format `issue/<nomor-issue>-<deskripsi-singkat>`
- [ ] Scope PR hanya mencakup satu issue terkait
- [ ] Semua teks UI lewat resource dan kuncinya ada di `values/` (English) dan `values-in/` (Indonesia) (tidak ada teks literal di Compose)
- [ ] Istilah fitur denoiser di UI dan dokumen publik adalah "Noise Reduction" (bukan "AI", "Model AI", atau "Peredam Noise")
- [ ] Tidak ada file rahasia, model besar, atau audio uji pribadi yang ikut ter-commit (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, `*.onnx`, `*.bin`, `*.tflite`, `*.wav`, `.idea/`)
- [ ] Tampilan Compose aman terhadap *Edge-to-Edge* (`WindowInsets`: status bar, cutout, navigation bar, IME)
