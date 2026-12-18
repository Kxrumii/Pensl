---
title: "VOCA — Project Knowledge Vault"
type: project-home
status: active
updated: 2026-12-02
tags: [voca, android, kotlin, project-vault]
---

# VOCA — Pelatih Presentasi Audio Lokal

> **Tujuan vault:** menjadi sumber dokumentasi proyek VOCA yang konsisten untuk keputusan produk, arsitektur, pelaksanaan, pengujian, dan rilis. Dokumen ini membedakan keputusan yang sudah disepakati, asumsi awal, serta hal yang masih perlu dibuktikan.

## Keputusan proyek yang sudah dikonfirmasi

- **Publikasi Google Play:** wajib. Target proyek bukan hanya menghasilkan AAB yang siap diunggah; rilis harus melewati proses Play Console dan berhasil dipublikasikan pada track Production.
- **Akun developer:** sudah tersedia dan pengguna menyatakan sudah dapat melakukan publikasi. Jenis akun dan tanggal pembuatan masih perlu dicatat untuk menentukan kewajiban closed testing 12 tester/14 hari.
- **Workflow GitHub:** satu issue = satu branch = satu PR. Branch dibuat dari `main`, PR diarahkan langsung ke `main`, lalu digabung oleh project owner dengan **Squash and Merge** setelah review dan CI lolos. Tidak ada branch `develop`.

## Ringkasan proyek

VOCA direncanakan sebagai aplikasi Android native berbasis Kotlin dan Jetpack Compose untuk membantu pengguna berlatih presentasi berbahasa Indonesia. Arah produk saat ini adalah menggabungkan perekaman audio lokal, analisis sinyal audio (DSP), transkripsi lokal (STT), serta review hasil latihan.

**Status dokumentasi:** baseline rencana telah disusun dan diaudit pada 2 Desember 2026. Pengguna telah mengonfirmasi bahwa aplikasi wajib dipublikasikan di Google Play Store dan telah memiliki akun developer yang dapat digunakan. Workflow GitHub juga telah diputuskan mengikuti pola SBS. Vault belum memuat bukti bahwa implementasi sudah dimulai, pembagian anggota telah ditetapkan, atau keputusan teknis berisiko tinggi sudah lolos PoC. Karena itu, status dokumen teknis ditandai *needs-review*, bukan dianggap final.

## Mulai dari sini

1. Baca [[00-Home/01-Status-Proyek]] untuk mengetahui keadaan dokumentasi dan keputusan yang belum tersedia.
2. Baca [[00-Home/02-Panduan-Pemeliharaan-Vault]] untuk aturan merawat struktur, status dokumen, dan tautan.
3. Baca [[06-Project-Management/01-Audit-dan-Rekomendasi]] untuk temuan kritis dan rekomendasi peninjauan rencana.
4. Baca [[06-Project-Management/02-Decision-Log]] sebelum mengubah keputusan produk atau teknis.
5. Gunakan [[03-Execution/02-Daftar-Issue-VOCA]] sebagai rancangan backlog; sinkronkan dengan issue GitHub setelah repository dibuat.

## Peta dokumen

### 00 — Home
- [[00-Home/01-Status-Proyek]] — baseline, asumsi, dan data proyek yang belum dikonfirmasi.
- [[00-Home/02-Panduan-Pemeliharaan-Vault]] — konvensi penulisan, status, tautan, dan pemeliharaan.

### 01 — Product
- [[01-Product/01-Visi-Produk-dan-Diferensiasi]] — masalah, pengguna sasaran, proposisi nilai, dan hipotesis kompetitor.
- [[01-Product/02-Scope-MVP-dan-Koreksi-Draft]] — batas MVP, fitur yang ditunda, dan koreksi terhadap rancangan sebelumnya.

### 02 — Architecture
- [[02-Architecture/01-Arsitektur-Dual-Phase-Pipeline]] — gambaran alur audio real-time dan pemrosesan pascarekam.
- [[02-Architecture/02-Tech-Stack-dan-Modul]] — teknologi, struktur paket, dan kontrak antarmodul.
- [[02-Architecture/03-Skema-Database-dan-Storage]] — entitas, relasi, penyimpanan privat, dan kebijakan backup.
- [[02-Architecture/04-Spesifikasi-DSP-dan-STT-Lokal]] — rancangan DSP dan metrik audio yang masih perlu divalidasi.

### 03 — Execution
- [[03-Execution/01-Pembagian-Tim-dan-Jalur-Kerja]] — pembagian jalur kerja dan batas kepemilikan.
- [[03-Execution/02-Daftar-Issue-VOCA]] — backlog VOCA-01 sampai VOCA-20 beserta acceptance criteria.
- [[03-Execution/03-Roadmap-Timeline-dan-Kill-Switch]] — asumsi jadwal, PoC STT, dan fallback.
- [[03-Execution/04-Git-Workflow-dan-Standar-Kode]] — branching, commit, PR, dan keamanan repository.

### 04 — Quality
- [[04-Quality/01-Checklist-Pengujian-UAT-dan-Edge-Case]] — unit test, UAT perangkat, dan edge case.

### 05 — Release
- [[05-Release/01-Checklist-Rilis-dan-Closed-Testing]] — target API, privasi, Data Safety, aset, serta jalur rilis Play Store.

### 06 — Project Management
- [[06-Project-Management/01-Audit-dan-Rekomendasi]] — review kritis terhadap kelayakan produk dan konsistensi rencana.
- [[06-Project-Management/02-Decision-Log]] — keputusan yang perlu dibuat dan keputusan yang sudah divalidasi.
- [[06-Project-Management/03-Risk-Register]] — risiko produk, teknis, jadwal, dan rilis.

### 99 — References
- [[99-References/01-Referensi-Teknis-dan-Kebijakan]] — rujukan primer yang dicek pada 2 Desember 2026.

## Aturan penggunaan vault

- **Jangan menganggap `needs-review` sebagai keputusan final.** Angka performa, ambang DSP, estimasi ukuran model, dan klaim kompetitor harus dibuktikan.
- **Jangan menimpa keputusan secara diam-diam.** Catat perubahan pada Decision Log beserta alasan dan dampaknya.
- **Issue VOCA bukan nomor issue GitHub.** Kode `VOCA-01` dan seterusnya adalah ID internal backlog; tautkan nomor GitHub aktual setelah issue dibuat.
- **Alur GitHub:** buat satu branch untuk satu GitHub Issue dari `main`, gunakan satu PR yang menargetkan `main`, dan gunakan Squash and Merge oleh project owner. Jangan membuat/menggunakan `develop`; jangan menggabungkan beberapa issue yang tidak terkait ke satu branch/PR.
- **Publikasi adalah kriteria selesai proyek.** AAB yang berhasil dibuat atau diunggah ke testing track belum berarti target rilis selesai; bukti publikasi Production harus dicatat.
- **Sumber resmi lebih diutamakan** untuk kebijakan Android dan Google Play. Simpan tanggal pemeriksaan karena persyaratan platform dapat berubah.
- **Tidak ada kredensial atau data audio pengguna** yang boleh disimpan di vault/repository.
