---
title: "Checklist pengujian, UAT dan edge case — VOCA"
type: quality
status: needs-review
updated: 2026-12-18
tags: [voca, testing, qa, uat]
---

# Checklist pengujian, UAT dan edge case

Kembali ke [[README|Beranda VOCA]].

Semua kotak di bawah **belum diisi**. Centang hanya berdasarkan hasil yang benar-benar dijalankan, dan catat build, perangkat dan hasilnya. Hasil CI hijau membuktikan unit test, lint dan build, bukan perilaku di perangkat. Skenario penerimaan canvas ada di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]].

## 1. Tes otomatis

Dijalankan lewat CI "Build, Lint & Unit Tests" dan lokal dengan `./gradlew :dsp:test :app:testDebugUnitTest :app:lintDebug`.

- [x] DSP studio: tes unit untuk filter, expander, EQ, de-esser, kompresor, normalizer, limiter, `StudioDspChain`, `WavCodec`, `PracticeAudioAnalyzer`. Tes ini memakai sinyal sintetis.
- [x] Data: `RecordingSessionRepositoryTest`, `PracticePresetRepositoryTest`, `BuiltInPresetsTest`, `AudioFileManagerTest`.
- [x] Noise Reduction: `AiModelCatalogTest`, `AiModelManagerTest`, `DeviceCapabilityCheckerTest` (nama kelas belum diganti, #9).
- [ ] Migrasi Room v1 ke v2 dengan skema terekspor (#11).
- [ ] Ketahanan rekaman: rekaman terputus dipulihkan jadi sesi, dan pembersihan tidak menghapus rekaman yang sedang berjalan (#7, #11).
- [ ] Session ke Take: sesi lama menjadi satu take (#11).
- [ ] Kelengkapan terjemahan: setiap kunci di `values/` (English) ada di `values-in/` (Indonesia), tidak ada teks literal di UI (#11).

## 2. UAT build release di perangkat fisik

Pasang dari track pengujian atau dari APK hasil `bundletool`. Gunakan perangkat yang tersedia dan catat model serta versi Android; tidak ada syarat jumlah perangkat.

| ID | Skenario | Ekspektasi | Status |
|---|---|---|---|
| UAT-01 | Instal perdana, buka aplikasi | Tidak crash. Preset bawaan tersedia. Bahasa mengikuti sistem | `[ ]` |
| UAT-02 | CRUD project: buat, ubah, hapus, daftar | Data bertahan setelah aplikasi ditutup dan dibuka | `[ ]` |
| UAT-03 | CRUD preset pribadi dan sesi | Sama seperti UAT-02. Menghapus sesi menghapus file WAV | `[ ]` |
| UAT-04 | Latihan: rekam, pause, resume, layar mati, stop | Rekaman berjalan, notifikasi service terlihat, durasi sesuai WAV | `[ ]` |
| UAT-05 | Matikan proses saat merekam, buka lagi | Rekaman tidak hilang atau ditandai tidak lengkap | `[ ]` |
| UAT-06 | Review: playback, marker jeda, catatan manual | Marker membawa ke waktu yang benar pada WAV | `[ ]` |
| UAT-07 | Studio: unduh model Noise Reduction, proses, bandingkan A/B, ekspor | Verifikasi checksum, hasil dapat diputar dan diekspor | `[ ]` |
| UAT-08 | Studio dengan rekaman 10 dan 20 menit | Tidak OOM dan puncak heap hampir konstan terhadap durasi (#27). Sebelum streaming selesai: rekaman yang melewati batas ditolak dengan pesan batas durasi, bukan crash (#8, sudah dicoba di emulator) | `[ ]` |
| UAT-09 | Ganti bahasa sistem Indonesia ↔ English | Semua teks mengikuti, termasuk yang dibentuk dari data | `[ ]` |
| UAT-10 | Riwayat: filter, buka, hapus | Hasil sesuai, record dan file ikut terhapus | `[ ]` |

## 3. Edge case kritis

- [ ] Izin mikrofon ditolak: tampilkan penjelasan dan pintasan ke Pengaturan; jangan mulai merekam.
- [ ] Izin notifikasi ditolak (Android 13+): perekaman tetap berjalan; notifikasi service masih terlihat di Task Manager.
- [ ] Service tidak bisa dimulai: pengguna melihat pesan jelas, tidak ada file setengah jadi.
- [ ] Mikrofon dicabut atau tidak tersedia: sesi berhenti aman, WAV tidak korup tanpa status.
- [ ] Rekaman sangat singkat atau tanpa suara: tidak crash, tidak ada pembagian nol.
- [ ] Panggilan telepon atau audio lain masuk: rekaman mengikuti kebijakan interupsi; playback mengikuti Audio Focus.
- [ ] Rotasi layar dan perubahan konfigurasi: timer, service dan posisi playback tidak ter-reset tanpa alasan.
- [ ] WAV hilang atau korup: layar menampilkan pesan aman dan tetap membuka metadata.
- [ ] Unduhan model putus: status gagal jelas, unduhan parsial tidak dipakai, bisa diulang.
- [ ] Penyimpanan hampir penuh: peringatan jelas, data yang ada tidak hilang.
- [ ] Pause dan resume berulang: marker tetap relatif terhadap WAV.
- [ ] Backup dan restore: data tidak ikut cloud backup dan device transfer (uji keduanya terpisah).
- [ ] 16 KB page size: periksa semua `.so` di AAB per ABI lalu uji pada lingkungan 16 KB.

## 4. Bukti pengujian

Untuk tiap pengujian yang dijalankan, catat versi aplikasi atau commit, perangkat (model, SoC, RAM, Android), versi dependency dan model, kondisi jaringan, input, hasil yang diharapkan, hasil aktual, dan bukti (log atau screenshot). Untuk pengukuran memori atau kecepatan, catat metode ukurnya.
