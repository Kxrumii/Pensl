---
title: "Decision Log VOCA"
type: decision-log
status: active
updated: 2026-12-02
tags: [voca, decisions, governance]
---

# Decision Log VOCA

Kembali ke [[README|Beranda VOCA]].

Catat setiap keputusan produk/teknis yang memiliki dampak lintas dokumen. Status `OPEN` berarti belum diputuskan; `PROPOSED` berarti ada rekomendasi namun belum disetujui; `ACCEPTED` berarti sudah disepakati; `VALIDATED` berarti telah dibuktikan dengan implementasi/pengujian.

## Keputusan terbuka

| ID | Topik | Status | Rekomendasi sementara | Dampak |
|---|---|---|---|---|
| D-001 | Persona utama | OPEN | Fokus awal mahasiswa yang berlatih presentasi akademik; persona lain sekunder | UX, positioning, skenario uji |
| D-002 | Pause semantics & definisi laju bicara | OPEN | Rekomendasi: tombol Pause menghentikan timer target; WPM memakai durasi sesi aktif (termasuk jeda alami saat merekam, tidak termasuk manual Pause), sedangkan articulation rate memakai active-speaking duration. Simpan wall-clock duration terpisah bila dibutuhkan | Timer, WPM, timeline, database |
| D-003 | Teleprompter atau cue cards | OPEN | Mulai dari cue cards; teleprompter auto-scroll di luar MVP kecuali diperlukan | Scope, UI, data model |
| D-004 | Filler akustik | PROPOSED | Hanya kandidat eksperimental pada MVP; jangan jadikan skor final tanpa validasi | Klaim produk, DSP, QA |
| D-005 | Monotone score | OPEN | Tunda skor 0–100; tampilkan insight deskriptif setelah validasi prosodi | Evaluator, UI, UX copy |
| D-006 | WPM fallback | PROPOSED | Jika STT gagal, hilangkan WPM; jangan ganti WPM dengan SPM | MVP dan fallback |
| D-007 | STT/runtime/model | OPEN | Benchmark `sherpa-onnx` + kandidat Whisper Tiny/Base; pin versi dan model setelah PoC | Ukuran, performa, lisensi, 16 KB |
| D-008 | Model distribution | OPEN | Bandingkan direct download, PAD delivery mode, dan ukuran artefak lewat prototipe | Onboarding, offline, AAB, permission |
| D-009 | Backup data | OPEN | Tentukan apakah data latihan/transkrip boleh masuk cloud backup atau tidak | Privacy, backup rules, restore |
| D-010 | Target publikasi Google Play | ACCEPTED | Aplikasi wajib dipublikasikan pada track Production; bukan hanya Play Store-ready. Akun developer sudah tersedia. | Scope, timeline, QA, release |
| D-011 | Pembagian tim | OPEN | Konfirmasi assignee dan kapasitas kerja tiap anggota | Timeline dan risiko bottleneck |
| D-012 | Timeline akademik | OPEN | Isi tanggal kickoff, demo, dan tenggat resmi; hitung mundur dari tanggal tetap | Roadmap |
| D-013 | Package ID / branding | OPEN | Pilih applicationId final dan validasi nama/listing sebelum membuat app di Play Console | Identitas aplikasi |
| D-014 | Minimum Android | PROPOSED | `minSdk 26` dipertahankan hanya bila cakupan perangkat/kelas memang membutuhkan | Testing matrix, kompatibilitas |
| D-015 | Ambang lulus PoC STT | OPEN | Tetapkan WER/CER, filler recall, batas RTF/latensi, peak RAM, serta korpus dan perangkat uji sebelum PoC | Keputusan lanjut/tunda STT |
| D-016 | Klasifikasi akun Play Console & syarat testing | OPEN | Catat Personal/Organization serta tanggal pembuatan akun; tentukan apakah syarat closed testing 12 tester/14 hari berlaku. | Kalender rilis dan Production access |
| D-017 | Workflow GitHub | ACCEPTED | Satu GitHub Issue = satu branch `issue/<nomor>-<deskripsi>` = satu PR langsung ke `main`; review + CI; hanya project owner melakukan Squash and Merge; tanpa `develop`. | Branching, CI, review, proteksi main |

## Keputusan yang telah dikonfirmasi pengguna

- **D-010 — ACCEPTED:** VOCA harus berhasil dipublikasikan di Google Play Store Production. Akun developer sudah tersedia dan pengguna menyatakan dapat melakukan publikasi. Jenis akun/tanggal pembuatan masih perlu dicatat untuk memeriksa syarat testing.
- **D-017 — ACCEPTED:** GitHub mengikuti pola SBS, satu issue satu branch satu PR langsung ke `main`; setelah review dan CI, hanya project owner yang melakukan Squash and Merge. Tidak menggunakan `develop`.

## Keputusan baseline yang tercantum di rancangan

Berikut ini adalah arah kerja yang dapat dipakai sebagai baseline sementara, tetapi belum otomatis dianggap tervalidasi:

- Android native dengan Kotlin dan Jetpack Compose.
- Arsitektur local-first tanpa akun dan backend pada MVP.
- Audio capture melalui `AudioRecord`, format target PCM 16-bit mono 16 kHz.
- Data lokal melalui Room dan file privat aplikasi.
- DSP real-time serta STT pascarekam.
- Media3 ExoPlayer untuk playback.

## Cara menyetujui keputusan

1. Bahas pertanyaan dan opsi.
2. Ubah status menjadi `ACCEPTED`, tulis keputusan serta alasan.
3. Saat sudah diuji, catat perangkat, versi dependency, data uji, hasil, dan evidence lalu ubah menjadi `VALIDATED`.
4. Perbarui dokumen yang terdampak dan cantumkan ID keputusan, misalnya `D-002`.
