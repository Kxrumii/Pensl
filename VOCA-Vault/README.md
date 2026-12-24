---
title: "VOCA — Project Knowledge Vault"
type: project-home
status: active
updated: 2026-12-25
tags: [voca, pensl, android, kotlin, project-vault]
---

# VOCA — Ruang Latihan Vokal

> **Tujuan vault:** sumber dokumentasi proyek VOCA untuk keputusan produk, arsitektur, pelaksanaan, pengujian dan rilis. Dokumen membedakan keputusan yang disepakati, hasil implementasi, asumsi, dan hal yang masih perlu dibuktikan.

## Keputusan proyek yang sudah dikonfirmasi

- **Publikasi:** VOCA harus live di Google Play Production paling lambat **8 Januari 2027** (D-010, D-012). Syarat tugas UAS: aplikasi memiliki CRUD dan dirilis di Google Play, tanpa demo (D-032).
- **Batas v1:** canvas ringkas ditambah build pengaman. Bila canvas terlambat, ia menjadi v1.1 (D-031).
- **Identitas:** `applicationId` `app.project.kel2` (D-013). Fitur peredam derau dinamai "Noise Reduction" (D-047). Dukungan Indonesia dan English (D-034).
- **Repo:** `Kxrumii/VOCA` dengan riwayat bersih. Nomor issue GitHub adalah satu-satunya acuan backlog (D-035).
- **Workflow:** satu issue = satu branch = satu PR langsung ke `main`, Squash and Merge setelah review dan CI (D-017).

> [!note] Pensl V2.0 sedang dikerjakan
> Arah V2.0 (pengolah efek audio dengan node editor, identitas baru **Pensl**, tema Kertas & Pensil / Papan Tulis & Kapur, dan maskot stickman tanpa wajah) dikerjakan di branch `v2/audio-editor` dan belum masuk `main`. Dokumen v1 di vault ini tetap menggambarkan VOCA 1.0.0. Lihat D-070 sampai D-092 di [[06-Project-Management/02-Decision-Log|Decision Log]] dan status terbaru di [[00-Home/01-Status-Proyek]].

## Ringkasan proyek

VOCA adalah aplikasi Android native (Kotlin, Jetpack Compose) untuk berlatih berbicara dan bersuara: presentasi, pidato, menyanyi, voice acting dan dubbing. Pengguna menyusun layar latihan dari alat (timer, naskah, PDF, gambar, audio), merekam, lalu memproses hasilnya di Studio dengan Noise Reduction dan rantai DSP. Semuanya berjalan di perangkat, tanpa akun dan tanpa backend.

**Status per 21 Desember 2026:** VOCA 1.0.0 tayang di Google Play Production. Rincian, batas verifikasi, dan hal yang masih terbuka ada di [[00-Home/01-Status-Proyek]]. Dokumen teknis yang belum terbukti di perangkat tetap ditandai `needs-review`.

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
- [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]] — spesifikasi V2.0 (draf): pengolah efek audio dengan node editor.

### 02 — Architecture
- [[02-Architecture/01-Arsitektur-Core-Audio-dan-Mode]] — jalur audio dan dua mode.
- [[02-Architecture/02-Tech-Stack-dan-Modul]] — teknologi dan struktur modul.
- [[02-Architecture/03-Skema-Database-dan-Storage]] — skema Room v1, storage dan rencana v2.
- [[02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction]] — rantai DSP dan model Noise Reduction.
- [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi]] — alat, tampilan dan sinkronisasi.
- [[02-Architecture/06-Project-dan-Media-Library]] — project, Media Library dan storage canvas.
- [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]] — mesin audio C++, graf node, dan ekspor V2.0 (draf).
- [[02-Architecture/08-Hasil-Spike-Mesin-Real-Time]] — hasil ukur spike mesin audio real-time di HP (draf).
- [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]] — riset sistem serupa dan praktik real-time untuk mesin graf V2 (draf).

### 03 — Execution
- [[03-Execution/02-Daftar-Issue-VOCA]] — peta backlog (#1 sampai #28).
- [[03-Execution/03-Roadmap-Timeline-dan-Gate]] — gate, fallback dan risiko jadwal.
- [[03-Execution/04-Git-Workflow-dan-Standar-Kode]] — branching, commit, PR dan keamanan repo.
- [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] — strategi dua lapis, batas v1 dan skenario penerimaan.
- [[03-Execution/06-Roadmap-V2]] — tahap, gate, dan cara kerja V2.0 di branch `v2/audio-editor`, termasuk hasil verifikasi Tahap 1 dan Tahap 2 (draf).
- [[03-Execution/12-Rencana-Implementasi-Tahap-4-Library-dan-Data]] — rencana Tahap 4: Library, database versi 4, impor, pemutaran, dan ekspor dasar (disetujui 23 Desember 2026).
- [[03-Execution/13-Rencana-Implementasi-Tahap-4b-Ekspor-dan-Converter]] — rencana Tahap 4b: ekspor detail, MP3, converter batch, dan menerima berkas lewat Share (disetujui 23 Desember 2026).
- [[03-Execution/07-Rencana-Implementasi-Tahap-1-Mesin-Inti]] — rencana implementasi Tahap 1: mesin audio inti.
- [[03-Execution/08-Rencana-Implementasi-Tahap-2-Port-DSP-dan-Noise-Reduction]] — rencana implementasi Tahap 2: port DSP v1 ke node dan Noise Reduction offline (selesai, hasil di Roadmap).
- [[03-Execution/09-Rencana-Implementasi-Tahap-3-Efek-Kreatif]] — rencana implementasi Tahap 3: efek kreatif (selesai, hasil di Roadmap).
- [[03-Execution/10-Rencana-Implementasi-Tahap-3b-Efek-Dasar-dan-Shimmer]] — rencana implementasi Tahap 3b: efek dasar tambahan, shimmer, dan susunan bergaya Purpl (kode selesai dan lolos uji HP, menunggu dengar).
- [[03-Execution/11-Rencana-Implementasi-Tahap-3c-Node-Pendar]] — desain node Pendar (chorus + shimmer reverb), dibangun per modul (keempat modul selesai, gate beban di HP lolos; digantikan arsitektur multi-node oleh D-089).
- [[03-Execution/14-Rencana-Induk-V2-Canvas-dan-Rilis]] — rencana induk V2.0 dari canvas hingga pembaruan listing `app.project.kel2`.
- [[03-Execution/15-Desain-UX-Fase-2]] — desain UX 3 jalur, mode Ringkas/Canvas, interaksi node, dan waveform proses.
- [[03-Execution/16-Rencana-Stabilisasi-Pensl-V2]] — rencana stabilisasi dan status verifikasi kandidat Pensl V2.0 menuju rilis.
- [[03-Execution/17-Audit-dan-Rencana-Validasi-Pensl]] — audit lanjutan dan rencana validasi otomatis serta perangkat fisik Pensl V2.0.

### 04 — Quality
- [[04-Quality/01-Checklist-Pengujian-UAT-dan-Edge-Case]] — tes otomatis, UAT dan edge case.
- [[04-Quality/02-Validasi-Pensl-24-Des]] — hasil validasi emulator, ekspor beku, dan uji D-084 di perangkat fisik (24 Desember 2026).
- [[04-Quality/03-Fase-1-Buffer-dan-Pitch-Pensl]] — hasil eksperimen buffer dan optimasi Pitch granular saat mix nol.
- [[04-Quality/04-Validasi-D084-Pensl-V2]] — hasil diagnostik `CallbackProbe`, optimasi DSP/ADPF (`5dc2f02`), dan uji D-084 `pendar` 600 detik (25 Desember 2026).

### 05 — Release
- [[05-Release/01-Checklist-Rilis-Play-Store]] — kepatuhan teknis, izin, Data Safety, listing dan bukti rilis.

### 06 — Project Management
- [[06-Project-Management/01-Audit-Statis-18-Des]] — audit statis kode dan rencana.
- [[06-Project-Management/02-Decision-Log]] — keputusan, termasuk yang digantikan.
- [[06-Project-Management/03-Risk-Register]] — risiko dan mitigasi.
- [[06-Project-Management/04-Audit-Pensl-V2-24-Des]] — audit menyeluruh dan langkah reproduksi Pensl V2.0 (24 Desember 2026).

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
