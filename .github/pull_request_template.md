## Ringkasan Perubahan
Jelaskan perubahan yang benar-benar dibuat dan alasannya.

- **GitHub Issue:** Closes #
- **ID Backlog Internal (opsional):** `VOCA-XX`
- **Target Branch:** `main` *(wajib langsung ke `main`, Squash and Merge oleh project owner)*

## Acceptance Criteria yang Dipenuhi
- [ ] Kriteria 1
- [ ] Kriteria 2

## Pengujian yang Dijalankan & Hasil Aktual
> Jangan mencentang atau menulis lulus jika perintah/pengujian belum benar-benar dijalankan.

- [ ] `./gradlew lintDebug`
- [ ] `./gradlew testDebugUnitTest`
- [ ] `./gradlew assembleDebug`
- [ ] Uji langsung di emulator / perangkat fisik (sebutkan perangkat & versi Android):

## Dampak Teknis & Privasi (isi bila relevan)
- **Database / Storage / Backup:**
- **Permission / FGS:**
- **Performa / Kompatibilitas (API 36 / 16 KB page size):**
- **Privasi / Data Safety:**

## Screenshot / Rekaman (wajib untuk perubahan UI)
<!-- Lampirkan screenshot atau rekaman jika ada perubahan tampilan -->

## Checklist Standar Tim & Keamanan Repo
- [ ] Branch dibuat dari `main` terbaru dengan format `issue/<nomor-issue>-<deskripsi-singkat>`
- [ ] Scope PR hanya mencakup satu issue terkait
- [ ] Tidak ada file rahasia, model AI besar, atau audio uji pribadi yang ikut ter-commit (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, `*.onnx`, `*.bin`, `*.tflite`, `*.wav`)
- [ ] Tampilan Compose aman terhadap *Edge-to-Edge* (`WindowInsets`: status bar, cutout, navigation bar, IME)
