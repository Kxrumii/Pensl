---
title: "Risk Register VOCA"
type: risk-register
status: active
updated: 2026-12-02
tags: [voca, risk, project-management]
---

# Risk Register VOCA

Kembali ke [[README|Beranda VOCA]].

| ID | Risiko | Probabilitas | Dampak | Mitigasi / trigger | Pemilik |
|---|---|---|---|---|---|
| R-01 | Whisper tidak cukup mempertahankan filler spontan Bahasa Indonesia | Tinggi | Tinggi | PoC dengan data berlabel; ukur WER dan filler recall sebelum mengunci MVP | Jalur B (TBD) |
| R-02 | Inferensi STT lambat/OOM pada perangkat minimum | Sedang–tinggi | Tinggi | Benchmark perangkat terendah, catat peak RAM/RTF, siapkan fallback scope | Jalur B (TBD) |
| R-03 | Deteksi filler akustik false positive | Tinggi | Sedang–tinggi | Tampilkan sebagai kandidat, uji precision/recall, jangan skor final | Jalur A (TBD) |
| R-04 | Pitch variability disalahartikan sebagai kualitas/monoton | Tinggi | Sedang | Tunda skor absolut dan validasi dengan penilaian manusia | Jalur A (TBD) |
| R-05 | Pause membuat waktu sesi dan timestamp WAV berbeda | Sedang | Tinggi | Putuskan dua clock dan simpan pemetaan offset | Jalur A/B (TBD) |
| R-06 | Database/transkrip ikut cloud backup tanpa disclosure | Sedang | Tinggi | Putuskan backup policy dan audit semua domain backup | Jalur B (TBD) |
| R-07 | Native dependency tidak kompatibel 16 KB atau ABI tertentu | Sedang | Tinggi | Uji setiap `.so` sejak PoC dan pada artefak release | Jalur A/B (TBD) |
| R-08 | Ketergantungan download model / host eksternal gagal | Sedang | Sedang | Pin SHA-256, retry/resume, mirror dan fallback delivery | Jalur B (TBD) |
| R-09 | FGS mikrofon gagal dimulai akibat lifecycle/permission | Sedang | Tinggi | Mulai dari visible Activity; uji API 26, 33, 34, 36 | Jalur A (TBD) |
| R-10 | 10–12 minggu tidak cukup untuk fitur, testing, release, dan laporan | Tinggi | Tinggi | Scope gate, tanggal akademik nyata, potong fitur interpretatif lebih awal | PM (TBD) |
| R-11 | Pembagian jalur tidak seimbang; A/B menjadi bottleneck | Sedang–tinggi | Tinggi | Estimasi story per anggota dan review kapasitas sebelum assignment | PM (TBD) |
| R-12 | Klaim kompetitor/market tidak akurat | Sedang | Sedang | Riset sumber primer bertanggal dan validasi pengguna | Product (TBD) |
| R-13 | Publikasi Production tertunda karena closed testing, Production access, policy review, atau perbaikan listing | Sedang–tinggi | Tinggi | Catat tipe/tanggal akun; cek requirement di Play Console sejak awal; jadwalkan track testing dan buffer review; siapkan privacy policy/listing sebelum submission | Release owner (TBD) |

## Aturan pengelolaan

- Nilai probabilitas/dampak di atas adalah estimasi awal, bukan hasil kuantitatif.
- Review risiko setiap akhir fase dan saat keputusan PoC berubah.
- Risiko tinggi yang sudah terjadi harus dihubungkan ke issue GitHub dan memiliki owner.
