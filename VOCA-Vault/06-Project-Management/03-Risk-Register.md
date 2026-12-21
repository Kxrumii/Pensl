---
title: "Risk Register VOCA"
type: risk-register
status: active
updated: 2026-12-21
tags: [voca, risk, project-management]
---

# Risk Register VOCA

Kembali ke [[README|Beranda VOCA]].

Nilai probabilitas dan dampak adalah estimasi awal, bukan hasil kuantitatif. Dasar temuan ada di [[06-Project-Management/01-Audit-Statis-18-Des]].

| ID | Risiko | Prob. | Dampak | Mitigasi dan pemicu | Issue |
|---|---|---|---|---|---|
| R-01 | Akun kami tidak punya izin unggah atau rilis di Play Console | Sedang | Sangat tinggi | Verifikasi di G0.5; minta pemilik akun kampus menambah izin | #16 |
| R-02 | Syarat 12 tester × 14 hari ternyata berlaku | Rendah–sedang | Sangat tinggi | Minta bukti Detail akun. Bila berlaku, tinjau ulang tenggat | #16 |
| R-03 | Review Google lebih lama dari cadangan | Sedang | Tinggi | Submit build pengaman lebih awal; sisakan cadangan sepekan | #16 |
| R-04 | Rekaman hilang saat proses mati | Sedang | Tinggi | Pemulihan WAV terputus sudah ada dan dicoba di HP (PR #25). Panggilan masuk belum diuji | #7 |
| R-05 | Foreground Service gagal mulai tanpa umpan balik | Sedang | Tinggi | Tampilkan galat ke pengguna; uji API 26, 33, 34, 36 | #7 |
| R-06 | OOM pada Studio untuk rekaman panjang | Tinggi | Tinggi | Guard memori dan `largeHeap` sudah ada (PR #26, batas sekitar 3 menit). Akarnya diselesaikan dengan pemrosesan per potongan | #8, #27 |
| R-07 | Lisensi atau hosting model Noise Reduction bermasalah | Sedang | Tinggi | Verifikasi LICENSE tiap model; pindahkan hosting; sediakan mirror | #10 |
| R-08 | Native `.so` tidak lolos 16 KB di artefak release | Rendah | Tinggi | `check_sherpa_16kb.sh` lulus pada hasil build release (PR #31). Ulangi pada `.aab` yang benar-benar diunggah | #13 |
| R-09 | Dua bahasa tidak lengkap atau teks membeku di database | Sedang | Sedang | Kerjakan #9 sebelum layar baru; uji `en-XA` | #9, #11 |
| R-10 | Canvas tidak selesai sebelum tenggat | Sedang–tinggi | Sedang | Aturan fallback: 30 Des, kirim build pengaman saja | #1–#6 |
| R-11 | Migrasi Room v1 ke v2 merusak data lama | Rendah | Tinggi | Tes migrasi dengan skema terekspor lulus di emulator (PR #38). Belum dicoba dengan data nyata dari HP | #1, #11 |
| R-12 | Klaim privasi tidak cocok dengan aliran data nyata | Sedang | Tinggi | Audit merged manifest dan SDK sebelum menjawab Data Safety | #15 |
| R-13 | `main` tidak benar-benar terlindungi | Sedang | Sedang | Buktikan penegakan ruleset; aktifkan approval saat ada kolaborator | #18 |
| R-14 | Streaming Studio memakan jadwal atau menurunkan kualitas suara (klik di sambungan, volume tidak konsisten) | Sedang–tinggi | Tinggi | Dua lintasan untuk statistik global, overlap di sambungan, tes kesetaraan dengan mode lama, uji dengar di perangkat. Fallback: v1.0 terbit dengan batas durasi dari guard | #27 |
| R-15 | Penyimpanan project dengan `REPLACE` menghapus data turunan lewat FK (edit project menghapus halaman, alat, dan menautkan rekaman jadi kosong) | Terjadi, sudah diperbaiki | Tinggi | Ditemukan lewat tes saat mengerjakan #1. Diganti `@Upsert`, dan ada tes regresi (PR #38). Periksa ulang bila ada DAO baru yang memakai `OnConflictStrategy.REPLACE` pada tabel induk | #1 |
| R-16 | Kunci rilis hilang atau belum dibuat | Sedang | Sangat tinggi | Pemilik akun membuat dan menyimpannya; pakai Play App Signing. Repo hanya membaca `keystore.properties` lokal yang tidak di-commit | #14 |
| R-17 | Belum ada uji di perangkat fisik (panggilan masuk, penyimpanan penuh, proses dimatikan, uji dengar streaming) | Tinggi | Sedang–tinggi | Sisihkan waktu sebelum G3. Hasil emulator sudah ada tetapi tidak menggantikan HP | #17 |
| R-18 | Tipe foreground service `mediaProcessing` terpotong saat dijalankan (`ServiceCompat` mengubah tipe jadi `dataSync`, terbaca `0x1` di HP Android 16), dan Google bisa meminta klarifikasi atas deklarasi tiga tipe | Sedang | Sedang | Tiga tipe dan dua video demo sudah dikirim 20 Des 2026 sesuai manifest. Layanan tetap berjalan sebagai foreground. Perbaikan tipe di 1.0.1. Review lolos tanpa permintaan klarifikasi (21 Des 2026). Bila Google meminta kemudian, siapkan jawaban dari `docs/PLAY_CONSOLE_ANSWERS.md` | #46, #104 |
| R-19 | Status pedagang (trader) belum dideklarasikan padahal distribusi mencakup negara EU. Banner di Console meminta deklarasi dan tombolnya nonaktif untuk akun yang diundang | Sedang | Sedang | Minta pemilik akun kampus mengisinya sebelum batas yang tertera di banner (Februari 2027). Bila tidak sempat, kecualikan negara EU dari distribusi | - |
| R-20 | Syarat uji tertutup (12 tester × 14 hari) berlaku bila akun personal dibuat setelah 13 November 2023. Jenis dan tanggal akun belum terbukti | Tidak terjadi | - | Production tayang 21 Desember 2026 tanpa uji tertutup. Tetap meminta bukti Detail akun ke pemilik akun kampus untuk catatan, tidak mendesak | - |

## Aturan pengelolaan

- Review risiko di setiap gate dan saat ada keputusan yang berubah.
- Risiko yang sudah terjadi dihubungkan ke issue GitHub dan diberi pemilik.
