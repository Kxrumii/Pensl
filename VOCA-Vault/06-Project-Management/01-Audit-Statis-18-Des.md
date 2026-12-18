---
title: "Audit statis kode dan rencana — 18 Desember 2026"
type: project-audit
status: reviewed-with-open-decisions
reviewed: 2026-12-18
tags: [voca, audit, risk]
---

# Audit statis kode dan rencana, 18 Desember 2026

Kembali ke [[README|Beranda VOCA]].

Pemeriksaan ini **statis**: membaca kode, konfigurasi dan CI di `main`. Tidak ada temuan di bawah yang direproduksi di perangkat. Tiap temuan punya issue yang menutupnya.

## Temuan

| # | Temuan | Dampak | Issue |
|---|---|---|---|
| 1 | `cleanupOrphanRecordingFiles` dijalankan di `AppContainer.initializeAsync` dan menghapus WAV yang tidak ada di database | Bila proses mati saat merekam sebelum sesi tercatat, rekaman hilang tanpa jejak | #7 |
| 2 | `RecordingSessionController` membungkus `MicrophoneRecordingService.start` dengan `runCatching` | Kegagalan memulai Foreground Service tidak terlihat pengguna | #7 |
| 3 | `StudioProcessingPipeline` membaca seluruh WAV ke memori (`WavCodec.readMono16Bit`) | Rekaman panjang berisiko OOM, terutama dengan model 48 kHz | #8 |
| 4 | MossFormer2 INT8 (±90 MB) diunduh dari Hugging Face pribadi; lisensi tiap model dan runtime belum diverifikasi | Risiko ketersediaan dan kepatuhan lisensi | #10 |
| 5 | `values-en` dan `localeConfig` belum ada; `strings.xml` berisi 136 string. Pencarian cepat masih menemukan teks literal di UI (19 `Text("...")`) dan pesan literal di ViewModel/core (7) | Dua bahasa belum mungkin. Hitungan pasti diambil di #9 | #9 |
| 6 | Sebagian label Indonesia tersimpan di database (nama preset bawaan, dan sebagainya) | Label membeku pada satu bahasa | #9 |
| 7 | UI dan dokumen publik masih memakai "AI Denoiser" dan "Model AI" | Bertentangan dengan D-033 dan memancing pertanyaan kebijakan AI | #9, #15 |
| 8 | Alur redesign (canvas, take, media library) belum ada di kode; skema Room masih v1 | Perlu migrasi dan pengujian | #1, #11 |
| 9 | Tidak ada tes instrumentasi yang membuktikan perekaman fisik, lifecycle service atau migrasi | Perilaku di perangkat belum terbukti | #11, #17 |
| 10 | CI memunculkan peringatan deprecation Node.js 20 dan `actions/setup-java@v4` | Bisa gagal saat runner berganti | #14 |
| 11 | Ruleset `main` belum terbukti menegakkan check wajib dan belum menuntut approval | Perlindungan `main` belum teruji | #18 (catatan) |
| 12 | Akun Play kami hanya diundang; izin unggah dan rilis serta bukti jenis akun belum diverifikasi | Tanpa ini tidak ada jalur ke Play | #16 |

## Yang sudah baik

- Jalur rekam dan Studio sudah berbagi controller, dan durasi dihitung dari frame PCM.
- Marker dibatasi pada tiga jenis yang tervalidasi (`LONG_PAUSE`, `USER_NOTE`, `SECTION_MARKER`); tidak ada klaim filler atau monotone di kode.
- Semua domain dikecualikan dari cloud backup dan device transfer.
- Tidak ada SDK analytics, iklan atau crash reporting pada katalog dependency.
- `minSdk 26`, `targetSdk 36`, R8 aktif, dan skrip pemeriksaan 16 KB berjalan di CI.
- Rilis CI hijau: unit test `:dsp` dan `:app`, lint, `assembleDebug`, `assembleRelease`.

## Batas audit

Tidak dijalankan: tes di perangkat fisik, profil heap, `bundleRelease` per ABI, uji backup dan restore, verifikasi lisensi model, pemeriksaan Detail akun Play Console.
