---
title: "Scope v1 — VOCA"
type: product
status: needs-review
updated: 2026-12-18
tags: [voca, scope, v1]
---

# Scope v1

Kembali ke [[README|Beranda VOCA]].

Batas v1 diputuskan di D-031: canvas ringkas ditambah build pengaman. Syarat tugas hanya CRUD dan rilis di Google Play (D-032), jadi urutan prioritas adalah rilis lebih dulu, canvas sesudahnya bila sempat. Tabel fitur per tahap ada di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]].

## 1. Masuk build pengaman

| Area | Isi |
|---|---|
| CRUD | Project, preset pribadi dan sesi: tambah, ubah, hapus, daftar. Terlihat jelas dan teruji |
| Latihan | Timer, naskah, referensi (PDF, gambar, audio), rekam |
| Studio | DSP studio, Noise Reduction, perbandingan A/B, ekspor WAV dan M4A |
| Riwayat | Daftar sesi, filter, marker jeda panjang dan catatan manual |
| Ketahanan | Rekaman yang terputus dipulihkan (#7). Studio menolak rekaman yang terlalu panjang dengan pesan yang jelas, bukan crash OOM (#8, batas sekitar 3 menit dengan `largeHeap`) |
| Bahasa | Indonesia dan English, istilah "Noise Reduction" (#9, D-047) |
| Rilis | Ikon adaptif dan splash (#12), R8 dan 16 KB (#13), signing dan CI release (#14), AAB dan track pengujian (#16) |

## 1.1 Masuk streaming Studio (menyusul build pengaman)

Studio memproses rekaman per potongan sehingga pemakaian memori tetap kecil berapa pun durasinya (#27, D-036). Syarat selesainya: rekaman 10 dan 20 menit diproses tanpa OOM dan hasilnya setara dengan mode lama. Bila belum lolos gate, v1.0 tetap terbit dengan batas durasi dari guard dan batas itu dijelaskan di listing.

## 2. Masuk canvas ringkas

Hybrid Home (3 tab), project dengan banyak halaman, grid berbasis template dengan ukuran sel diatur lewat tombol, alat Timer/Text/PDF/Gambar/Audio, Linked Timer, Layout Lock dan Practice Mode, Apply as New, Session→Take sederhana, History global. Rincian di [[01-Product/04-Canvas-Halaman-dan-Preset]] dan [[01-Product/05-Sesi-Rekaman-dan-Studio]].

## 3. Di luar v1

| Fitur | Alasan |
|---|---|
| STT, WPM, kandidat filler, skor monotone, pitch | Perlu PoC dengan ambang numerik dan korpus berlabel. D-004 sampai D-007 SUPERSEDED |
| Drag/resize bebas, Split, Freeform, Undo/Redo | Terlalu besar untuk tenggat. v1.1 atau lebih |
| Smart Replace, Configurable Sync, mode Link dengan Relink, Tool/Project Preset | v1.1 |
| Import audio dan konverter format, riwayat versi hasil Studio | v1.1 (D-057). Butuh decoder multi-format dan pilihan codec, serta tabel hasil baru dengan migrasi Room |
| Video, A–B loop, voice command, pelacakan naskah | v1.3 atau lebih |
| Akun, cloud sync, backend, leaderboard | Bertentangan dengan arah berjalan di perangkat |
| Analisis kamera, kontak mata, gestur | Di luar produk |

## 4. Batas klaim

- Fitur yang bersyarat pengujian tidak boleh dipasarkan sebagai kemampuan yang sudah akurat.
- Noise Reduction adalah fitur pemrosesan audio. Jangan menyebutnya "AI" di UI, listing atau dokumen publik (D-033, D-047).
- Grafik progres dan metrik lain baru masuk setelah definisinya stabil dan datanya bisa diuji.
