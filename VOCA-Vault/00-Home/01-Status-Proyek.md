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
| Perekaman | Di `main`, pemulihan dicoba di HP | Rekaman terputus dipulihkan dan peringatan mikrofon dibisukan sudah ada (#7, PR #25). Panggilan masuk belum dicoba |
| Memori Studio | Guard dan streaming di `main` | Guard dan `largeHeap` (#8, PR #26) dan pemrosesan per potongan (#27, PR #37): puncak heap Java 3 sampai 27 MB untuk rekaman 1 sampai 20 menit (emulator). Kualitas suara pada ucapan nyata belum didengar |
| Noise Reduction | Di `main` | Lima model neural network yang diunduh sekali. Mirror di GitHub Release `models-v1`, atribusi lisensi, dan peringatan jaringan berbayar (#10, PR #36). Unduhan dari Release belum dicoba di HP |
| Analisis ucapan | Tidak masuk v1 | STT, WPM, filler dan monotone ditunda (D-004 sampai D-007 SUPERSEDED) |
| Bahasa | Di `main` | Indonesia dan English (#9, PR #30; D-034). `values/` English (default), `values-in/` Indonesia. Belum diuji di HP |
| Canvas | Di `main` | Skema v2 dan migrasi (#38), workspace dan Session ke Take (#39), Hybrid Home (#40), preset halaman (#41), Review Sesi (#42), History global (#43), tes inti (#44). Diuji di emulator, belum di perangkat fisik |
| Build rilis | Di `main`, belum diunggah | Verifikasi R8 dan 16 KB (#31), signing dan CI (#32), AAB 58 MB dengan unduhan per ABI 14 sampai 17 MB (#33), privacy policy dan listing (#34), ikon dan splash (#35) |
| Repo dan CI | Siap | `Kxrumii/VOCA`, riwayat bersih, CI hijau, ruleset `main` aktif (D-035) |
| `applicationId` | Selesai | `app.project.kel2` (D-013) |
| Play Console | Belum | Aplikasi "Apl Kelompok 2" sudah dibuat akun kampus. Akun yang dipakai hanya diundang. Izin unggah dan rilis belum diverifikasi, belum ada build yang diunggah |
| Tenggat | 8 Januari 2027 | Production di Google Play (D-010, D-012) |

Semua PR pekerjaan v1.0 (#30 sampai #44) sudah di-merge ke `main` pada 18 Desember 2026. Yang tersisa bukan kode, tetapi uji di perangkat fisik, kunci rilis, build bertanda tangan, dan unggahan oleh pemilik akun. Peta PR ada di [[03-Execution/02-Daftar-Issue-VOCA]].

## Asumsi yang tidak boleh dianggap fakta

- Semua perangkat sasaran mendukung perekaman 48 kHz secara identik.
- Kecepatan (RTF) tiap model Noise Reduction di perangkat sasaran. Angka di katalog berasal dari benchmark lama.
- Ukuran AAB dan unduhan per ABI sudah diukur (PR #33), tetapi dari keystore sementara. Ukuran build yang diunggah bisa sedikit berbeda.
- Jenis akun Play Console (organisasi atau dibuat sebelum 13 November 2023). Belum ada bukti dari Detail akun.
- Perilaku canvas dan streaming di perangkat fisik. Sudah dijalankan di emulator (alur dari Home sampai Riwayat pada gabungan semua branch, dua bahasa), belum di HP. Skenario gangguan (panggilan masuk, penyimpanan penuh, proses dimatikan) belum dicoba.
- Kualitas suara hasil streaming pada ucapan nyata. Tes otomatis memakai sinyal sintetis dan menunjukkan selisih level p95 sekitar 5,7 dB pada jendela Sherpa; perlu didengar langsung.

## Informasi yang perlu dilengkapi

1. Bukti jenis dan tanggal pembuatan akun Play Console, dan konfirmasi bahwa akun yang dipakai boleh mengunggah dan merilis (minta ke pemilik akun kampus).
2. Bentuk pengumpulan tugas yang diminta dosen (tautan listing saja, atau ditambah repo atau laporan).
3. Perangkat Android yang tersedia untuk uji (model dan versi Android).
4. Negara distribusi dan tanggal pengajuan ke Google Play.
5. Kunci rilis (keystore) belum ada. Pemilik akun perlu membuat dan menyimpannya (D-046).
6. Nama dan email kontak developer untuk privacy policy dan listing, feature graphic 1024x500, dan ikon final bila berbeda dari ikon sementara.

## Aturan pembaruan status

Perbarui tabel ini setelah ada bukti yang dapat diperiksa: issue GitHub, PR, commit, hasil build, hasil uji perangkat, atau keputusan. Jangan tandai pekerjaan selesai hanya karena acceptance criteria telah ditulis.
