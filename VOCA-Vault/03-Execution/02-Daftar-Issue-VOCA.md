---
title: "Daftar issue VOCA"
type: backlog
status: active
updated: 2026-12-18
tags: [voca, backlog, issues]
---

# Daftar issue VOCA

Kembali ke [[README|Beranda VOCA]].

Acuan backlog adalah **nomor issue GitHub** di repo `Kxrumii/VOCA`, bukan ID internal (D-035). Dokumen ini hanya peta ringkas; acceptance criteria dan status terkini ada di issue. Bila keduanya berbeda, issue yang benar.

Satu issue satu branch satu PR ([[03-Execution/04-Git-Workflow-dan-Standar-Kode]]). Label: `bug`, `feature`, `ui-ux`, `data`, `audio`, `core`, `security`, `testing`, `docs`, `release`, `playstore`, `setup`.

## Build pengaman (target G1)

| # | Judul | Label |
|---|---|---|
| 7 | Ketahanan rekaman: pemulihan WAV terputus, error FGS terlihat, interupsi | bug, audio |
| 8 | Guard memori Studio dan pengukuran puncak heap | core, audio |
| 9 | Dua bahasa (Indonesia, English) dan istilah Noise Reduction | ui-ux, feature |
| 10 | Distribusi model Noise Reduction: mirror, lisensi, peringatan jaringan | data, security |
| 12 | Adaptive icon (monochrome), Splash Screen API, dan Predictive Back | ui-ux, playstore |
| 13 | Verifikasi R8 dan 16 KB page size pada build release | playstore, release |
| 14 | Signing rilis, CI build release, dan audit manifest (termasuk versi GitHub Actions) | release, security |
| 16 | Kesiapan rilis Play: ukuran AAB, bukti akun, dan track pengujian | playstore, release |

Per 18 Des 2026: #7 selesai lewat PR #25, #8 selesai lewat PR #26. Yang belum tercentang di #7: kegagalan Foreground Service dan panggilan masuk belum dicoba di perangkat.

## Streaming Studio (target G1.5)

| # | Judul | Label |
|---|---|---|
| 27 | Studio streaming: proses audio per potongan untuk rekaman panjang | core, audio, dsp, feature |

## Canvas ringkas (target G2)

| # | Judul | Label |
|---|---|---|
| 1 | Skema v2: project, halaman, dan Tool Registry | data, feature |
| 2 | Workspace canvas ringkas: grid, alat, Layout Lock, Practice Mode | ui-ux, feature |
| 3 | Hybrid Home dan navigasi 3 tab | ui-ux, feature |
| 4 | Preset halaman bawaan (Apply as New) | ui-ux, feature |
| 5 | Review sesi dan take | data, feature |
| 6 | History global (sesi dan take) | data, ui-ux |
| 11 | Tes ketahanan rekaman, migrasi, Session ke Take, dan kelengkapan terjemahan | testing |

## Rilis (target G3)

| # | Judul | Label |
|---|---|---|
| 15 | Privacy policy publik, Data Safety, dan listing Play dua bahasa | playstore, docs |
| 17 | Pengujian end-to-end build release di perangkat fisik | release, testing |
| 20 | Laporan akhir dan bukti rilis | docs |
| 22 | Paket pengumpulan akhir dan tag v1.0.0 | release, docs |

#20 dan #22 diturunkan menjadi pekerjaan kecil karena syarat tugas hanya CRUD dan rilis di Google Play (D-032). #21 (slide dan video demo) ditutup sebagai tidak berlaku karena tidak ada demo.

## Dokumentasi dan repo

| # | Judul | Status |
|---|---|---|
| 18 | Hygiene repo: template, ruleset `main`, label, dan `.idea` | Selesai |
| 19 | Sinkronisasi VOCA-Vault dan README dengan arah desain terbaru | Selesai |
| 28 | Sinkronisasi vault: keputusan streaming Studio di v1.0 dan jadwal baru | Selesai (PR #29) |

## Riwayat merge per 18 Desember 2026 (malam)

Semua PR berikut di-merge dengan squash ke `main`. PR yang bertumpuk di-rebase ke `main` hanya dengan commit miliknya sebelum di-merge.

| Issue | PR | Isi |
|---|---|---|
| #9 | #30 | Dua bahasa dan istilah Noise Reduction |
| #10 | #36 | Mirror model, atribusi lisensi, peringatan jaringan |
| #27 | #37 | Studio streaming |
| #1 | #38 | Skema v2, migrasi, halaman |
| #2 | #39 | Workspace canvas dan Session ke Take |
| #3 | #40 | Hybrid Home dan 3 tab |
| #4 | #41 | Preset halaman |
| #5 | #42 | Review Sesi |
| #6 | #43 | History global |
| #11 | #44 | Tes inti |
| #13 | #31 | Verifikasi R8 dan 16 KB |
| #14 | #32 | Signing, CI rilis, audit manifest |
| #16 | #33 | Ukuran AAB dan kesiapan Play |
| #15 | #34 | Privacy policy, jawaban Play Console, listing |
| #12 | #35 | Ikon, splash, dan Predictive Back |
| #46 | #47 | Pemrosesan Studio di foreground service |
| #48 | #49 | Mode Noise Reduction saja |
| #50 | #51 | Mekanik canvas dan Timer mulai bersama rekaman |
| #52 | #53 | Istilah Noise Reduction |
| #54 | #55 | Art direction Studio dan Paper |
| #83 | #84 | Panel izin mikrofon, label Mode di Appearance, dan petunjuk notifikasi |
| #85 | #86 | Alat latihan di ukuran kecil, tambah page dari Workspace, waveform, dan kedip saat membuka layar |
| #87 | #88 | Redesign Practice Review dan label rekaman pulihan di History |
| #89 | #90 | Kunci portrait di HP, cache pemrosesan di Storage, pesan offline, dan sisa temuan uji |

PR memakai `Refs`, bukan `Closes`, bila ada kriteria yang belum terpenuhi (umumnya uji di perangkat fisik), jadi issue-nya sengaja masih terbuka. Konflik saat merge hanya terjadi di dua berkas checklist rilis antara #31 dan #35, diselesaikan dengan mempertahankan hasil verifikasi dari #31 dan #33 serta catatan ikon dan Predictive Back dari #35.

Ruleset `main`: syarat branch harus up to date dengan `main` (strict) dimatikan agar PR bertumpuk bisa di-merge berurutan. Check CI "Build, Lint & Unit Tests" tetap wajib dan jumlah approval tetap 0. Syarat strict bisa dinyalakan lagi dari pengaturan ruleset.

## Hasil uji gabungan (#17, sebagian)

Sebelum di-merge, seluruh branch digabung di branch lokal sementara (tidak di-push) dan dibangun: unit test (dsp dan app), lint 0 error dengan 16 warning, `assembleDebug`, `assembleRelease`, dan `check_sherpa_16kb.sh` lulus. Di emulator Pixel_10a (API 37, 16 KB) dengan data baru: Home, preset Cepat, timer dan rekam satu take, Ringkasan sesi, Review take, Riwayat, Quick Record, layar Model Noise Reduction, dan English tampil tanpa crash. Yang belum: perangkat fisik, panggilan masuk, penyimpanan penuh, proses dimatikan saat merekam, uji dengar hasil streaming, dan `.aab` hasil unggahan. Kriteria #17 karena itu belum terpenuhi.

## Urutan

Vault lebih dulu, lalu build pengaman, lalu streaming Studio (#27), lalu canvas. Tiap issue canvas harus dwibahasa sejak dibuat (D-034). Jadwal dan gate ada di [[03-Execution/03-Roadmap-Timeline-dan-Gate]].
