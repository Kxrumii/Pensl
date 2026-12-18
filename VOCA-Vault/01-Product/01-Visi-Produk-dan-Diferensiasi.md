---
title: "Visi produk dan diferensiasi — VOCA"
type: product
status: needs-review
updated: 2026-12-18
tags: [voca, product, vision]
---

# Visi produk dan diferensiasi

Kembali ke [[README|Beranda VOCA]].

## 1. Masalah

Orang yang berlatih berbicara atau bersuara (presentasi, pidato, menyanyi, voice acting, dubbing) biasanya memakai beberapa alat sekaligus: timer, naskah di aplikasi lain, PDF slide, dan perekam suara bawaan. Rekamannya lalu penuh derau dan sulit dirapikan. Tidak ada satu tempat yang menyatukan susunan latihan, perekaman, dan pembersihan suara.

## 2. Arah produk

VOCA adalah **ruang latihan vokal modular**. Pengguna menyusun layar latihan dari alat (timer, naskah, PDF, gambar, audio), merekam dari layar yang sama, lalu membersihkan dan memproses hasilnya di Studio. Rinciannya ada di [[01-Product/03-Redesign-Ruang-Latihan]].

Yang membedakan VOCA. Dua butir pertama sudah ada di kode; dua berikutnya adalah rencana v1:

- **Berjalan di perangkat.** Rekaman dan pemrosesan tidak dikirim ke server. Tidak ada akun dan tidak ada backend. Satu-satunya akses jaringan adalah mengunduh model Noise Reduction sekali.
- **Noise Reduction dan Studio.** Peredam derau berbasis neural network, rantai DSP (EQ, kompresor, de-esser, limiter), perbandingan A/B dan ekspor.
- **Susunan latihan yang bisa diatur (rencana).** Satu project, banyak halaman, alat yang bisa ditautkan (satu timer di banyak halaman).
- **Dua bahasa (rencana).** Indonesia dan English mengikuti bahasa sistem (D-034).

Klaim "sepenuhnya offline" dan "audio tidak pernah meninggalkan perangkat" hanya boleh dipakai setelah aliran data diverifikasi pada build final (manifest gabungan, SDK, backup, unduhan model). Lihat [[05-Release/01-Checklist-Rilis-Play-Store]].

## 3. Yang tidak dijanjikan

Analisis ucapan (transkrip, WPM, kandidat filler, skor monotone) ada di rancangan awal tetapi **tidak masuk v1**. Penjelasannya di D-004 sampai D-007. Jangan memasarkan fitur itu pada listing atau materi lain sebelum dikerjakan dan lolos ambang pengujian.

## 4. Identitas dan listing Play

- Nama merek: `VOCA`.
- Judul Play maksimal 30 karakter. Judul dan deskripsi dalam dua bahasa ditetapkan di issue #15 dan harus hanya memuat fitur yang benar-benar ada di build yang dirilis.
- `applicationId`: `app.project.kel2` (D-013), tidak bisa diubah setelah unggahan pertama.
- Kategori sasaran dan target audiens dijawab berdasarkan pengguna yang memang ditargetkan, bukan untuk menghindari kebijakan tertentu.

## 5. Validasi yang masih dibutuhkan

- Tentukan persona primer setelah v1 terbit (D-001 masih OPEN).
- Uji apakah pengguna memahami susunan canvas tanpa panduan. Awali dengan preset bawaan.
- Benchmark kompetitor berbasis sumber primer belum dibuat. Jangan membuat klaim tentang produk lain pada listing tanpa sumber dan tanggal pemeriksaan.
- Ukur keberhasilan lewat perilaku: pengguna menyelesaikan sesi, membuka hasilnya, dan kembali berlatih.
