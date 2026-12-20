---
title: "VOCA — Project Knowledge Vault"
type: project-home
status: active
updated: 2026-12-18
tags: [voca, android, kotlin, project-vault]
---

# VOCA — Ruang Latihan Vokal

> **Tujuan vault:** sumber dokumentasi proyek VOCA untuk keputusan produk, arsitektur, pelaksanaan, pengujian dan rilis. Dokumen membedakan keputusan yang disepakati, hasil implementasi, asumsi, dan hal yang masih perlu dibuktikan.

## Keputusan proyek yang sudah dikonfirmasi

- **Publikasi:** VOCA harus live di Google Play Production paling lambat **8 Januari 2027** (D-010, D-012). Syarat tugas UAS: aplikasi memiliki CRUD dan dirilis di Google Play, tanpa demo (D-032).
- **Batas v1:** canvas ringkas ditambah build pengaman. Bila canvas terlambat, ia menjadi v1.1 (D-031).
- **Identitas:** `applicationId` `app.project.kel2` (D-013). Fitur peredam derau dinamai "Noise Reduction" (D-047). Dukungan Indonesia dan English (D-034).
- **Repo:** `Kxrumii/VOCA` dengan riwayat bersih. Nomor issue GitHub adalah satu-satunya acuan backlog (D-035).
- **Workflow:** satu issue = satu branch = satu PR langsung ke `main`, Squash and Merge setelah review dan CI (D-017).

## Ringkasan proyek

VOCA adalah aplikasi Android native (Kotlin, Jetpack Compose) untuk berlatih berbicara dan bersuara: presentasi, pidato, menyanyi, voice acting dan dubbing. Pengguna menyusun layar latihan dari alat (timer, naskah, PDF, gambar, audio), merekam, lalu memproses hasilnya di Studio dengan Noise Reduction dan rantai DSP. Semuanya berjalan di perangkat, tanpa akun dan tanpa backend.

**Status per 18 Desember 2026:** aplikasi dengan Latihan, Studio, Riwayat dan model Noise Reduction sudah ada di kode. Canvas, dua bahasa dan perbaikan ketahanan belum dikerjakan. Belum ada build yang diunggah ke Play Console. Dokumen teknis ditandai `needs-review` sampai terbukti di perangkat.

## Mulai dari sini

1. [[00-Home/01-Status-Proyek]] untuk keadaan terkini dan asumsi yang belum terbukti.
2. [[06-Project-Management/02-Decision-Log]] sebelum mengubah keputusan produk atau teknis.
3. [[03-Execution/02-Daftar-Issue-VOCA]] untuk peta backlog; status terkini ada di GitHub.
4. [[03-Execution/03-Roadmap-Timeline-dan-Gate]] untuk jadwal dan gate.
5. [[00-Home/02-Panduan-Pemeliharaan-Vault]] untuk aturan merawat vault.

## Peta dokumen

### 00 — Home
- [[00-Home/01-Status-Proyek]] — status, asumsi dan informasi yang perlu dilengkapi.
- [[00-Home/02-Panduan-Pemeliharaan-Vault]] — konvensi penulisan, status dan tautan.

### 01 — Product
- [[01-Product/01-Visi-Produk-dan-Diferensiasi]] — masalah, arah produk dan batas klaim.
- [[01-Product/02-Scope-v1]] — apa yang masuk dan tidak masuk v1.
- [[01-Product/03-Redesign-Ruang-Latihan]] — peta redesign ruang latihan modular.
- [[01-Product/04-Canvas-Halaman-dan-Preset]] — canvas, halaman dan preset.
- [[01-Product/05-Sesi-Rekaman-dan-Studio]] — Session, Take, rekaman dan Studio.

### 02 — Architecture
- [[02-Architecture/01-Arsitektur-Core-Audio-dan-Mode]] — jalur audio dan dua mode.
- [[02-Architecture/02-Tech-Stack-dan-Modul]] — teknologi dan struktur modul.
- [[02-Architecture/03-Skema-Database-dan-Storage]] — skema Room v1, storage dan rencana v2.
- [[02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction]] — rantai DSP dan model Noise Reduction.
- [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi]] — alat, tampilan dan sinkronisasi.
- [[02-Architecture/06-Project-dan-Media-Library]] — project, Media Library dan storage canvas.

### 03 — Execution
- [[03-Execution/02-Daftar-Issue-VOCA]] — peta backlog (#1 sampai #28).
- [[03-Execution/03-Roadmap-Timeline-dan-Gate]] — gate, fallback dan risiko jadwal.
- [[03-Execution/04-Git-Workflow-dan-Standar-Kode]] — branching, commit, PR dan keamanan repo.
- [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] — strategi dua lapis, batas v1 dan skenario penerimaan.

### 04 — Quality
- [[04-Quality/01-Checklist-Pengujian-UAT-dan-Edge-Case]] — tes otomatis, UAT dan edge case.

### 05 — Release
- [[05-Release/01-Checklist-Rilis-Play-Store]] — kepatuhan teknis, izin, Data Safety, listing dan bukti rilis.

### 06 — Project Management
- [[06-Project-Management/01-Audit-Statis-18-Des]] — audit statis kode dan rencana.
- [[06-Project-Management/02-Decision-Log]] — keputusan, termasuk yang digantikan.
- [[06-Project-Management/03-Risk-Register]] — risiko dan mitigasi.

### 07 — Eksplorasi (ide, belum keputusan)
- [[07-Eksplorasi/01-Ide-Rekam-dan-Olah-Audio-Efek-Canvas-Node-dan-Tema-Pensil]] — ide jangka panjang: efek audio, canvas node, tema pensil, video promosi.

### 99 — References
- [[99-References/01-Referensi-Teknis-dan-Kebijakan]] — rujukan Android, Google Play dan sherpa-onnx.
- [[99-References/02-Referensi-Desain-Canvas]] — rujukan desain canvas.

## Aturan penggunaan vault

- **`needs-review` bukan keputusan final.** Angka performa, ambang DSP, ukuran model dan klaim kompetitor harus dibuktikan.
- **Jangan menimpa keputusan diam-diam.** Catat perubahan di Decision Log beserta alasan dan dampak.
- **Rujukan backlog adalah nomor issue GitHub.** Peta di vault bisa tertinggal; issue yang benar.
- **Publikasi adalah kriteria selesai.** AAB yang berhasil dibuat atau diunggah ke track pengujian belum berarti selesai; bukti Production harus dicatat.
- **Sumber resmi diutamakan** untuk kebijakan Android dan Google Play, dengan tanggal pemeriksaan.
- **Tidak ada kredensial atau data audio pengguna** di vault atau repo.
