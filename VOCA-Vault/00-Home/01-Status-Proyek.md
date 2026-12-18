---
title: "Status Proyek VOCA"
type: project-status
status: needs-review
updated: 2026-12-18
tags: [voca, project-status]
---

# Status Proyek VOCA

Kembali ke [[README|Beranda VOCA]].

## Status per 18 Desember 2026

Arah terbaru dirangkum di [[01-Product/03-Redesign-Ruang-Latihan]] dan [[06-Project-Management/02-Decision-Log]]. Backlog ada di GitHub (issue #1 sampai #28), petanya di [[03-Execution/02-Daftar-Issue-VOCA]].

| Area | Status | Catatan |
|---|---|---|
| Arah produk | Disepakati | Ruang latihan vokal modular, Hybrid Home, Grid Canvas multipage, Studio terpisah untuk v1 (D-018 sampai D-030) |
| Batas v1 | Disepakati | Canvas ringkas ditambah build pengaman (D-031), dan streaming Studio ikut v1.0 (D-036). Fallback: streaming atau canvas menjadi v1.1 |
| Syarat tugas | Diketahui | CRUD dan rilis di Google Play. Tanpa demo (D-032) |
| Platform | Berjalan | Android native, Kotlin, Jetpack Compose |
| Perekaman | Ada di kode, pemulihan dicoba di HP | AudioRecord 48 kHz mono PCM 16-bit ke WAV, controller bersama untuk Latihan dan Studio. Rekaman terputus dipulihkan dan peringatan mikrofon dibisukan sudah ada (#7, PR #25). Panggilan masuk belum dicoba |
| Memori Studio | Guard selesai, streaming belum | Guard dan `largeHeap` membatasi Studio sekitar 3 menit (#8, PR #26). Pemrosesan per potongan dikerjakan di #27 (D-036) |
| Peredam Noise | Ada di kode | Lima model neural network yang diunduh sekali. Lisensi dan hosting belum diverifikasi (#10) |
| Analisis ucapan | Tidak masuk v1 | STT, WPM, filler dan monotone ditunda (D-004 sampai D-007 SUPERSEDED) |
| Bahasa | Indonesia dan English (D-034, #9) | `values/` English (default), `values-in/` Indonesia, mengikuti bahasa sistem. Belum diuji di HP |
| Repo dan CI | Siap | `Kxrumii/VOCA`, riwayat bersih, CI hijau, ruleset `main` aktif (D-035) |
| `applicationId` | Selesai | `app.project.kel2` (D-013) |
| Play Console | Belum | Aplikasi "Apl Kelompok 2" sudah dibuat akun kampus. Akun kami hanya diundang. Izin unggah dan rilis belum diverifikasi, belum ada build yang diunggah |
| Tenggat | 8 Januari 2027 | Production di Google Play (D-010, D-012) |

## Asumsi yang tidak boleh dianggap fakta

- Semua perangkat sasaran mendukung perekaman 48 kHz secara identik.
- Kecepatan (RTF) tiap model Peredam Noise di perangkat sasaran. Angka di katalog berasal dari benchmark lama.
- Ukuran AAB dan ukuran unduhan per ABI. Belum diukur pada artefak release.
- Jenis akun Play Console (organisasi atau dibuat sebelum 13 November 2023). Belum ada bukti dari Detail akun.
- Perilaku redesign di perangkat fisik. Belum ada yang diimplementasikan atau diuji.

## Informasi yang perlu dilengkapi

1. Bukti jenis dan tanggal pembuatan akun Play Console, dan konfirmasi bahwa akun kami boleh mengunggah dan merilis (minta ke pemilik akun kampus).
2. Bentuk pengumpulan tugas yang diminta dosen (tautan listing saja, atau ditambah repo atau laporan).
3. Perangkat Android yang tersedia untuk uji (model dan versi Android).
4. Negara distribusi dan tanggal pengajuan ke Google Play.

## Aturan pembaruan status

Perbarui tabel ini setelah ada bukti yang dapat diperiksa: issue GitHub, PR, commit, hasil build, hasil uji perangkat, atau keputusan. Jangan tandai pekerjaan selesai hanya karena acceptance criteria telah ditulis.
