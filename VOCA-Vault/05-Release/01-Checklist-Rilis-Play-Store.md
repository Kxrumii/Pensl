---
title: "Checklist rilis Google Play — VOCA"
type: release-checklist
status: needs-review
updated: 2026-12-18
tags: [voca, playstore, compliance, privacy, release]
---

# Checklist rilis Google Play

Kembali ke [[README|Beranda VOCA]].

Versi ringkas yang ikut repo ada di `docs/PLAYSTORE_CHECKLIST.md`. Dokumen ini lebih lengkap. Centang hanya yang terbukti.

## 1. Target dan akun

VOCA harus tersedia di Google Play **Production** paling lambat **8 Januari 2027** (D-010, D-012). Strategi dan jadwal ada di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]].

- [ ] Akun Play Console kami boleh mengunggah dan merilis ke track pengujian dan Production (aplikasi "Apl Kelompok 2" dibuat akun kampus, akun kami diundang).
- [ ] Bukti jenis akun dan tanggal pembuatan dari Detail akun (diminta ke pemilik akun kampus). Rencana mengasumsikan organisasi atau dibuat sebelum 13 November 2023, sehingga 12 tester × 14 hari tidak berlaku (D-016). Bila ternyata berlaku, tenggat perlu ditinjau ulang.
- [ ] `applicationId` `app.project.kel2` terkonfirmasi cocok dengan aplikasi di Console sebelum unggahan pertama.
- [ ] Negara distribusi dan tanggal submit dicatat.

## 2. Kepatuhan teknis

- [x] `compileSdk` 36, `targetSdk` 36, `minSdk` 26.
- [ ] Edge-to-edge: semua layar Compose menangani `WindowInsets`.
- [ ] Predictive Back: `enableOnBackInvokedCallback` aktif (sudah di manifest); konfirmasi keluar saat merekam memakai `BackHandler` (#12).
- [ ] Adaptive icon dengan layer monochrome (sudah dideklarasikan di `mipmap-anydpi/ic_launcher.xml`; verifikasi tampilannya di #12) dan Splash Screen API (`installSplashScreen` sudah dipakai di `MainActivity`).
- [ ] R8: build release R8 lolos di CI. Verifikasi bahwa tidak ada fitur yang rusak pada AAB hasil R8 dan simpan `mapping.txt` (#13).
- [ ] 16 KB page size: `check_sherpa_16kb.sh` lolos di CI. Periksa AAB per ABI lalu uji pada lingkungan 16 KB (#13).
- [ ] Ukuran AAB dan unduhan per ABI diukur dengan `bundletool` (#16).
- [x] Backup: semua domain dikecualikan dari cloud backup dan device transfer (D-009). Uji backup dan restore belum dilakukan.

## 3. Izin manifest dan Data Safety

| Izin | Perlu? | Catatan |
|---|---|---|
| `RECORD_AUDIO` | Ya | Inti fitur merekam |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Ya | Menjaga rekaman saat layar mati atau aplikasi berpindah |
| `POST_NOTIFICATIONS` | Opsional | Notifikasi service tetap wajib. Penolakannya tidak boleh memblokir rekaman |
| `INTERNET` | Ya, terbatas | Hanya untuk mengunduh paket Peredam Noise. Jelaskan di privacy policy |
| Storage eksternal, lokasi, kontak | Tidak | Jangan ditambahkan |

Data Safety dijawab setelah audit merged manifest dan seluruh SDK. Data yang diproses lokal dan tidak dikirim ke luar perangkat tidak dihitung sebagai collection, tetapi unduhan paket, hosting model dan SDK tetap harus ditinjau. Jangan menyatakan audio "tidak pernah meninggalkan perangkat" sebelum aliran data diverifikasi (#15).

## 4. Aset listing dan privacy policy

- [ ] URL privacy policy publik, HTTPS, tanpa login, bukan PDF, tersedia dari dalam aplikasi dan Play Console. Dwibahasa (#15). Sumber: `docs/PRIVACY_POLICY.md`.
- [ ] Ikon 512×512 PNG 32-bit, feature graphic 1024×500.
- [ ] Screenshot asli dari build yang dirilis, hanya menampilkan fitur yang benar-benar ada.
- [ ] Judul (maks. 30 karakter), deskripsi singkat (maks. 80), deskripsi lengkap (maks. 4.000), masing-masing dalam Indonesia dan English.
- [ ] Kuesioner rating (IARC) dan target audiens dijawab sesuai pengguna yang ditargetkan produk.

## 5. Alur rilis

1. Unggah AAB ke track pengujian (Internal testing). Verifikasi instalasi, pembaruan, crash dan alur utama di perangkat yang tersedia.
2. Selesaikan isian Play Console (konten, privasi, Data Safety, rating, audiens, kontak).
3. Submit ke Production. **Butuh persetujuan eksplisit** sebelum mengunggah atau menerbitkan.
4. Periksa hasil review, perbaiki bila ada isu kebijakan, lalu rollout.
5. Pastikan listing bisa dibuka dari akun pengguna umum untuk wilayah sasaran, dan instal dari Play Store.

## 6. Bukti publikasi yang disimpan

- [ ] URL listing Production.
- [ ] `versionName`, `versionCode`, tanggal submit, tanggal approval, tanggal rollout.
- [ ] Screenshot status di Play Console dan halaman listing publik.
- [ ] SHA-256 AAB dan `mapping.txt` untuk versi yang sama.
- [ ] Wilayah dan status rollout.
- [ ] Catatan isu review dan perbaikannya.

## 7. Snapshot kebijakan (diperiksa 2 dan 17 Desember 2026)

- **Target API:** aplikasi baru dan pembaruan menargetkan API 36 atau lebih sejak 31 Agustus 2026.
- **16 KB page size:** halaman resmi Android menyebut 1 Februari 2027 sebagai batas rilis pembaruan yang tidak mendukungnya.
- **Privacy policy:** wajib untuk semua aplikasi. URL aktif, publik, tidak dibatasi geografi, bukan PDF.
- **Closed testing:** 12 tester × 14 hari hanya untuk akun personal yang dibuat setelah 13 November 2023.

Sumber dan tanggal pemeriksaan ada di [[99-References/01-Referensi-Teknis-dan-Kebijakan]]. Kebijakan berubah; periksa lagi sebelum submit.

## 8. Jangan dikunci sebelum diverifikasi

- Biaya pendaftaran dan lama review.
- Jumlah screenshot yang diminta (cocokkan dengan Console saat submit).
- Klaim privasi absolut ("100% privat", "tidak pernah meninggalkan perangkat").
