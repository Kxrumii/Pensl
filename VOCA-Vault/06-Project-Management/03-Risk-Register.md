---
title: "Risk Register VOCA"
type: risk-register
status: active
updated: 2026-12-18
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
| R-07 | Lisensi atau hosting model Peredam Noise bermasalah | Sedang | Tinggi | Verifikasi LICENSE tiap model; pindahkan hosting; sediakan mirror | #10 |
| R-08 | Native `.so` tidak lolos 16 KB di artefak release | Rendah–sedang | Tinggi | Periksa AAB per ABI, bukan hanya CI | #13 |
| R-09 | Dua bahasa tidak lengkap atau teks membeku di database | Sedang | Sedang | Kerjakan #9 sebelum layar baru; uji `en-XA` | #9, #11 |
| R-10 | Canvas tidak selesai sebelum tenggat | Sedang–tinggi | Sedang | Aturan fallback: 30 Des, kirim build pengaman saja | #1–#6 |
| R-11 | Migrasi Room v1 ke v2 merusak data lama | Rendah–sedang | Tinggi | Tes migrasi dengan skema terekspor; sesi lama menjadi satu take | #1, #11 |
| R-12 | Klaim privasi tidak cocok dengan aliran data nyata | Sedang | Tinggi | Audit merged manifest dan SDK sebelum menjawab Data Safety | #15 |
| R-13 | `main` tidak benar-benar terlindungi | Sedang | Sedang | Buktikan penegakan ruleset; aktifkan approval saat ada kolaborator | #18 |
| R-14 | Streaming Studio memakan jadwal atau menurunkan kualitas suara (klik di sambungan, volume tidak konsisten) | Sedang–tinggi | Tinggi | Dua lintasan untuk statistik global, overlap di sambungan, tes kesetaraan dengan mode lama, uji dengar di perangkat. Fallback: v1.0 terbit dengan batas durasi dari guard | #27 |

## Aturan pengelolaan

- Review risiko di setiap gate dan saat ada keputusan yang berubah.
- Risiko yang sudah terjadi dihubungkan ke issue GitHub dan diberi pemilik.
