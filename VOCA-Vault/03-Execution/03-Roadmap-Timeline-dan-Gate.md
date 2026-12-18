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
| **G0.5** | ~19 Des | Vault disinkronkan (#19) dan izin akun Play terverifikasi (unggah dan rilis) |
| **G1** | ~24 Des | Build pengaman siap: #7, #8, #9, #10, #12, #13, #14, #16 selesai. AAB release terunggah ke track pengujian dan dicoba di perangkat |
| **G1.5** | ~28 Des | Streaming Studio (#27) selesai: rekaman 10 dan 20 menit diproses tanpa OOM, hasilnya setara mode lama dan terdengar bersih di sambungan potongan |
| **G2** | ~31 Des | Canvas ringkas siap: #1 sampai #6 dan #11 selesai, lolos skenario penerimaan di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] |
| **G3** | ≤ ~4 Jan | Listing dan privacy policy siap (#15), E2E di perangkat (#17), build disubmit ke Production |

## Status gate per 18 Desember 2026 (malam)

Kode isi G1, G1.5, dan G2 sudah di `main` dan CI hijau, tetapi **belum ada gate yang lolos penuh**: belum ada AAB bertanda tangan yang diunggah ke track pengujian, dan uji di perangkat fisik belum dilakukan. Yang menentukan sekarang adalah kunci rilis dan unggahan oleh pemilik akun, lalu uji di HP.

## Aturan fallback

- Build pengaman yang lolos G1 dikirim ke Production lebih awal (sekitar 29 Des) supaya review Google sudah berjalan. Streaming dan canvas menyusul sebagai pembaruan.
- Bila streaming (#27) belum lolos G1.5 pada **30 Desember**, rilis tidak ditunda. Batas durasi Studio dari guard (sekitar 3 menit) dijelaskan di listing, dan streaming menjadi pembaruan atau v1.1.
- Bila canvas belum lolos G2 pada **31 Desember**, canvas menjadi v1.1.
- Bila izin rilis akun Play belum ada saat G0.5, minta pemilik akun kampus menambahkannya sebelum pekerjaan lain dilanjutkan. Tanpa izin ini tidak ada jalur ke Play.
- Bila syarat 12 tester × 14 hari ternyata berlaku (bukti akun belum dicatat), tenggat 8 Januari tidak realistis dan rencana ditinjau ulang bersama pemilik akun.

## Risiko jadwal

- Streaming (#27) menyentuh `:dsp`, denoiser, dan pipeline sekaligus, dan kualitas suaranya hanya bisa dipastikan dengan didengar. Risikonya dicatat di R-14.

- Review Google tidak bisa dijamin. Sisakan cadangan setidaknya sepekan sebelum 8 Januari.
- Dua bahasa menyentuh banyak layar. Kerjakan #9 sebelum layar canvas baru supaya tidak ada teks literal baru.
- Pengujian di perangkat fisik adalah bagian yang paling mudah tergeser. Sisihkan waktu sebelum G1 dan G3.

Risiko lain ada di [[06-Project-Management/03-Risk-Register]].
