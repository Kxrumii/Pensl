---
title: "Status Proyek VOCA"
type: project-status
status: needs-confirmation
updated: 2026-12-02
tags: [voca, project-status]
---

# Status Proyek VOCA

Kembali ke [[README|Beranda VOCA]].

## Baseline yang dapat dipastikan dari vault

| Area | Status dokumentasi | Catatan |
|---|---|---|
| Arah produk | Draft kerja | Aplikasi pelatih presentasi berbahasa Indonesia dengan analisis lokal. |
| Platform | Arah dipilih | Android native, Kotlin, Jetpack Compose. |
| Penyimpanan | Rancangan | Room dan direktori privat aplikasi. |
| Perekaman | Rancangan | `AudioRecord`, PCM 16 kHz mono, WAV. |
| Analisis | Belum tervalidasi | DSP real-time dan STT pascarekam. |
| Runtime STT | Kandidat | `sherpa-onnx` + Whisper multilingual; model/versi belum dibuktikan di perangkat sasaran. |
| Tim | Belum ditetapkan | Anggota tim tercantum; jalur dan assignee masih TBD. |
| Timeline | Asumsi | 10–12 minggu; tidak ada tanggal mulai/tenggat yang terkonfirmasi. |
| Play Store | Target dikonfirmasi | Pengguna menyatakan aplikasi wajib dipublikasikan di Google Play Store; akun developer sudah tersedia dan dapat digunakan. Jenis akun/tanggal pembuatan masih perlu dicek untuk menentukan apakah syarat 12 tester/14 hari berlaku. |
| GitHub workflow | Diputuskan | Mengikuti pola SBS: satu GitHub Issue → satu branch `issue/<nomor>-<deskripsi>` → satu PR langsung ke `main` → review/CI → project owner melakukan Squash and Merge. Tidak menggunakan `develop`. |
| Implementasi | Tidak ada bukti di vault | Dokumen yang diterima berisi rancangan; status repo, branch, issue, build, dan pengujian belum disediakan. |

## Asumsi yang tidak boleh dianggap fakta

- Target 60 detik audio selesai ditranskripsi dalam kurang dari 15 detik.
- Waktu pemrosesan 4–12 detik untuk rekaman 1–2 menit.
- Ukuran aplikasi 15–20 MB atau model 40–100 MB.
- Akurasi Whisper untuk Bahasa Indonesia dan kemampuannya mempertahankan kata pengisi.
- Akurasi kandidat `FILLER_ACOUSTIC_CANDIDATE`, metrik prosodi/monoton, dan kemungkinan SPM berbasis envelope energi (tidak disarankan sebagai metrik MVP).
- Semua perangkat sasaran mendukung perekaman 16 kHz secara identik.
- Semua anggota tim mempunyai perangkat, waktu, dan kemampuan teknis yang seimbang.

## Informasi proyek yang perlu dilengkapi

1. Nama mata kuliah/dosen, rubrik penilaian, tanggal demo, dan tenggat pengumpulan.
2. Jenis akun Play Console (personal/organization) dan tanggal pembuatan akun untuk menentukan apakah closed testing 12 tester/14 hari diwajibkan. Akun developer sudah tersedia; publikasi Production adalah target wajib.
3. Pembagian tanggung jawab final seluruh anggota tim.
4. Spesifikasi perangkat Android terendah yang tersedia untuk PoC dan UAT.
5. Definisi perilaku Pause/Resume untuk durasi, file audio, dan perhitungan WPM.
6. Repository GitHub VOCA dan nomor issue aktual untuk memetakan ID internal `VOCA-01`–`VOCA-20`.
7. Package name, detail listing, negara distribusi, dan tanggal target publikasi Google Play.

## Aturan pembaruan status

Perbarui tabel ini setelah ada bukti yang dapat diperiksa: issue GitHub, PR, commit, hasil build, hasil uji perangkat, atau keputusan rapat. Jangan tandai pekerjaan selesai hanya karena acceptance criteria telah ditulis.
