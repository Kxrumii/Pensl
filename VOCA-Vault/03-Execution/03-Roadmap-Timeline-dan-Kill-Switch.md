---
title: "Roadmap, Kill Switch PoC & Fallback Plan — VOCA"
tags: [voca, roadmap, timeline, risk-management]
status: needs-review
---

# Roadmap, *Kill Switch* PoC & *Fallback Plan*

Kembali ke [[README|Beranda VOCA]].

## 1. Realitas Jadwal (Asumsi awal 10–12 Minggu; belum menjadi komitmen)

> [!danger] Peringatan Tenggat Google Play
> **Publikasi Production di Google Play adalah target wajib proyek.** Akun developer sudah tersedia. Jenis akun dan tanggal pembuatannya masih harus dicatat untuk menentukan apakah persyaratan closed testing 12 tester/14 hari berlaku. Bila berlaku, sediakan sekurang-kurangnya jendela 14 hari berturut-turut setelah tester berhasil *opt-in*, ditambah waktu untuk memperbaiki temuan dan menjalani review Google Play yang durasinya tidak dapat dijamin.

| Fase | Minggu | Fokus Utama | Deliverable Kunci |
|---|---|---|---|
| **Fase 1: Fondasi & PoC** | Minggu 1–2 | `VOCA-01` s.d. `VOCA-03`, `VOCA-05` dasar, **PoC `VOCA-07`**, dan CI minimum | Proyek Compose SDK 36 jalan, kontrak *interface* aktif, **Keputusan Kill Switch STT lulus/gagal**. |
| **Fase 2: Core Engine** | Minggu 3–4 | `VOCA-04`, `VOCA-05`, `VOCA-06`, `VOCA-07`, `VOCA-09` | Rekam `.wav` 16 kHz + DSP bekerja, `ExoPlayer` siap, dan STT diintegrasikan hanya bila PoC lulus; bila gagal, jalur Pure-DSP tetap menjadi jalur MVP. |
| **Fase 3: Integrasi UI** | Minggu 5–6 | `VOCA-08`, `VOCA-10`, `VOCA-11`, `VOCA-12` | Alur lengkap: Buat Proyek → Latihan Live → Analisis DSP → Review Waveform & Riwayat; transkrip/WPM hanya muncul bila STT lulus PoC. |
| **Fase 4: Hardening & Rilis Awal** | Minggu 7 | `VOCA-13` s.d. `VOCA-17` | Unit test hijau, R8 + 16 KB page size lolos, `.aab` diuji di perangkat fisik, Privacy Policy online. |
| **Fase 5: Play Console Testing & Production** | Minggu 8–10+ | `VOCA-18` | Jalankan track testing yang sesuai; penuhi 12 tester/14 hari bila aturan akun mengharuskannya; selesaikan review dan publikasikan aplikasi pada track Production. Jadwalkan buffer review/perbaikan, bukan hanya durasi testing. |
| **Fase 6: Finalisasi Akademik & Rilis** | Minggu 10–12+ | `VOCA-19`, `VOCA-20` | Laporan UAS, *slide*, video demo, Git Tag `v1.0.0`, GitHub Release, dan verifikasi bahwa tag/commit cocok dengan build yang live. |

Jadwal 10–12 minggu tidak dapat dianggap cukup sebelum tanggal kickoff, tenggat akademik, jenis akun Play Console, dan status akses Production diverifikasi. Jika akun terkena syarat 12/14, masa tersebut harus menjadi dependency kalender yang tidak dapat dipadatkan hanya dengan menambah anggota tim.

---

## 2. *Kill Switch* PoC (Wajib Dievaluasi di Akhir Minggu ke-2)

Sebelum tim masuk ke integrasi penuh, Jalur B bersama Jalur A wajib menguji **satu skenario krusial** di ponsel Android dengan spesifikasi paling rendah milik anggota tim:

* **Skenario Uji:** Jalankan `sherpa-onnx` (Whisper Tiny INT8, bahasa `id`) pada file rekaman suara presentasi Bahasa Indonesia berdurasi **60 detik** (16 kHz, Mono, PCM 16-bit).
* **Kriteria Lulus (Semuanya Wajib Terpenuhi):**
  1. Waktu inferensi lokal **di bawah 15 detik** (ideal 4–10 detik).
  2. Aplikasi tidak mengalami *Out of Memory (OOM)* atau *crash* JNI.
  3. Sebelum pengujian, tetapkan ambang lulus numerik untuk WER/CER dan recall filler pada korpus berlabel; jangan memakai kriteria subjektif “cukup layak”.
  4. Library `.so` bawaan `sherpa-onnx` **lulus pemeriksaan 16 KB ELF page size** di APK Analyzer.

---

## 3. *Fallback Plan* Terukur (Jika *Kill Switch* STT Gagal)

Jika karena keterbatasan perangkat keras atau kompatibilitas `.so` 16 KB ternyata `sherpa-onnx` tidak layak dilanjutkan di akhir Minggu ke-2, **JANGAN mundur menjadi perekam suara polos manual**. Jalankan **VOCA Mode Pure-DSP**:

* Pertahankan seluruh `VOCA-05` (`AudioRecord` PCM 16 kHz) dan `VOCA-06` (DSP Murni Kotlin).
* Jangan mengganti WPM dengan SPM berbasis puncak envelope energi sebagai fallback MVP. Jika STT gagal, tampilkan metrik DSP yang sudah lolos validasi (misalnya jeda hening, level rekaman relatif, dan informasi pitch secara deskriptif); SPM dapat menjadi eksperimen terpisah setelah dibandingkan dengan anotasi manusia.
* Tetap sajikan insight DSP yang sudah lolos validasi pada *waveform* interaktif tanpa bergantung pada file `.so` C++:
  1. **Marker jeda hening panjang (`LONG_PAUSE`)**
  2. **Level rekaman relatif**
  3. **Informasi pitch/prosodi secara deskriptif** (tanpa skor monoton 0–100)
  4. **Penanda kandidat segmen voiced panjang** (eksperimental, bukan hitungan filler)

Dengan fallback ini, VOCA tetap dapat memberikan insight audio dasar. SPM berbasis energy-envelope bukan bagian dari fallback MVP; bila diteliti sebagai eksperimen, bandingkan dengan anotasi manusia dan jangan pernah melabelinya sebagai WPM. Ukuran aplikasi dan kompatibilitas 16 KB harus diukur pada artefak final, bukan dijanjikan di awal.


## 4. Kriteria PoC yang perlu dibuat objektif

Kriteria “transkrip cukup layak” harus diubah menjadi pengujian terukur:

- Gunakan beberapa sampel Bahasa Indonesia dengan izin, bukan hanya satu rekaman 60 detik.
- Variasikan pembicara, aksen, lingkungan, jarak mikrofon, jeda, kata pengisi, serta ucapan formal dan spontan.
- Ukur Word Error Rate (WER) atau Character Error Rate (CER), terutama untuk kata pengisi yang ingin dihitung.
- Catat processing time, real-time factor (waktu proses ÷ durasi audio), peak memory, ukuran model, ukuran AAR, crash/ANR, dan panas/performa perangkat.
- Tentukan perangkat minimum konkret (model, RAM, SoC, versi Android). “Ponsel terlemah tim” bukan spesifikasi yang dapat diulang.
- PoC harus menguji playback/transkrip yang gagal, audio kosong, audio bising, dan offline mode.

Hasil PoC menjadi gate keputusan: lanjut Whisper, ganti model/runtime, persempit metrik, atau gunakan fallback tanpa menyebut outputnya WPM.
