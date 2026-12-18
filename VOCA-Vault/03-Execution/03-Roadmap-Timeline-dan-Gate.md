---
title: "Roadmap, timeline dan gate — VOCA"
type: roadmap
status: needs-review
updated: 2026-12-18
tags: [voca, roadmap, timeline, risk-management]
---

# Roadmap, timeline dan gate

Kembali ke [[README|Beranda VOCA]].

Tenggat tetap **8 Januari 2027** (D-012). Tanggal gate di bawah adalah usulan per 18 Desember 2026, bukan komitmen, dan perlu ditinjau bila ada hasil yang mengubah kapasitas atau jadwal review Google.

## Gate

| Gate | Target | Syarat lolos |
|---|---|---|
| **G0** | Selesai | Repo `Kxrumii/VOCA` dengan riwayat bersih, CI hijau (unit test, lint, debug, release R8, `check_sherpa_16kb.sh`), ruleset `main` aktif, backlog #1 sampai #22 |
| **G0.5** | ~19 Des | Vault disinkronkan (#19) dan izin akun Play kami terverifikasi (unggah dan rilis) |
| **G1** | ~24 Des | Build pengaman siap: #7, #8, #9, #10, #12, #13, #14, #16 selesai. AAB release terunggah ke track pengujian dan dicoba di perangkat |
| **G2** | ~29 Des | Canvas ringkas siap: #1 sampai #6 dan #11 selesai, lolos skenario penerimaan di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] |
| **G3** | ≤ ~3 Jan | Listing dan privacy policy siap (#15), E2E di perangkat (#17), build disubmit ke Production |

## Aturan fallback

- Bila canvas belum lolos G2 pada **30 Desember**, kirim build pengaman saja ke Production. Canvas menjadi v1.1.
- Bila build pengaman lolos G1 dan canvas masih jauh, kirim build pengaman ke Production lebih awal (sekitar 29 Des) agar ada cadangan terhadap review Google. Canvas menyusul sebagai pembaruan.
- Bila izin rilis akun kami belum ada saat G0.5, minta pemilik akun kampus menambahkannya sebelum pekerjaan lain dilanjutkan. Tanpa izin ini tidak ada jalur ke Play.
- Bila syarat 12 tester × 14 hari ternyata berlaku (bukti akun belum dicatat), tenggat 8 Januari tidak realistis dan rencana ditinjau ulang bersama pemilik akun.

## Risiko jadwal

- Review Google tidak bisa dijamin. Sisakan cadangan setidaknya sepekan sebelum 8 Januari.
- Dua bahasa menyentuh banyak layar. Kerjakan #9 sebelum layar canvas baru supaya tidak ada teks literal baru.
- Pengujian di perangkat fisik adalah bagian yang paling mudah tergeser. Sisihkan waktu sebelum G1 dan G3.

Risiko lain ada di [[06-Project-Management/03-Risk-Register]].
