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
| 9 | Dua bahasa (Indonesia, English) dan istilah Peredam Noise | ui-ux, feature |
| 10 | Distribusi paket Peredam Noise: mirror, lisensi, peringatan jaringan | data, security |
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
| 28 | Sinkronisasi vault: keputusan streaming Studio di v1.0 dan jadwal baru | Dikerjakan (dokumen ini bagiannya) |

## Urutan

Vault lebih dulu, lalu build pengaman, lalu streaming Studio (#27), lalu canvas. Tiap issue canvas harus dwibahasa sejak dibuat (D-034). Jadwal dan gate ada di [[03-Execution/03-Roadmap-Timeline-dan-Gate]].
