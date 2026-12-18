---
title: "Checklist Pengujian Unit Test, UAT & Edge Case — VOCA"
tags: [voca, testing, qa, uat]
status: needs-review
---

# Checklist Pengujian Unit Test, UAT & *Edge Case*

Kembali ke [[README|Beranda VOCA]].

Dokumen ini adalah checklist pengujian yang harus diisi berdasarkan hasil aktual. Angka target performa STT dan ambang kualitas tidak dianggap lulus hanya karena aplikasi berhasil menghasilkan transkrip; ambangnya harus ditetapkan sebelum pengujian dan diuji pada korpus serta perangkat yang terdokumentasi.

## 1. Unit test otomatis

Unit test dibuat bersama masing-masing fitur dan dijalankan melalui `./gradlew testDebugUnitTest`. `VOCA-13` berfokus pada integration/regression test, *edge cases*, dan hardening, bukan menunda seluruh testing hingga akhir.

- [ ] **DSP — RMS & Noise Floor:** Sinyal amplitudo nol menghasilkan RMS 0; sinyal di atas ambang terdeteksi *voiced*; kalibrasi *noise floor* diuji pada sinyal sintetis dengan beberapa tingkat noise.
- [ ] **DSP — VAD & Jeda Panjang:** jeda hening di bawah ambang tidak dicatat; jeda di atas ambang menghasilkan `LONG_PAUSE` dengan `timestampMs` dan `durationMs` yang cocok dengan timeline WAV.
- [ ] **DSP — Pitch:** sinyal sintetis dengan frekuensi tetap dan bervariasi dipakai untuk menguji kestabilan ekstraksi F0, batas rentang, *unvoiced frame*, dan noise. Hasil ini tidak otomatis membuktikan kualitas prosodi atau membenarkan skor monoton.
- [ ] **Evaluator — WPM:** hanya diuji bila STT lulus PoC dan definisi durasi sesi telah disetujui. Uji transkrip kosong, durasi nol, Pause/Resume, serta aturan tokenisasi Bahasa Indonesia.
- [ ] **Evaluator — Kandidat filler leksikal:** hanya diuji bila STT lulus PoC. Uji frasa multi-kata, batas kata, konteks pemakaian, serta kasus ASR melewatkan/menormalkan disfluency. Hasil harus bernama kandidat dan dapat ditinjau, bukan dianggap label benar otomatis.
- [ ] **Database & Repository:** Room DAO menghapus relasi baris sesuai foreign key; repository juga menghapus file fisik dan dapat memulihkan keadaan bila operasi terhenti di tengah. Jangan menganggap `CASCADE DELETE` menghapus file filesystem.
- [ ] **Durasi & timeline:** `recordedAudioDurationMs`, `activeSessionDurationMs`, dan bila dipakai `wallClockDurationMs` tidak tercampur. Marker audio selalu menunjuk waktu relatif WAV.

## 2. Integration dan regression test

- [ ] Alur end-to-end: buat proyek → buat/edit/urutkan cue cards → mulai kalibrasi → rekam → Pause → Resume → Stop → review → hapus sesi.
- [ ] Penghentian rekaman dan penulisan WAV aman ketika pengguna menekan Stop, Activity ditutup, atau proses menerima interupsi sistem.
- [ ] Kegagalan STT tidak menghilangkan sesi atau WAV; status proses menjadi `FAILED` dengan pesan yang aman, sementara playback dan review DSP tetap dapat digunakan.
- [ ] Kandidat marker yang tidak memiliki timestamp kata presisi ditampilkan sebagai rentang/segmen, bukan seolah-olah menunjuk kata yang tepat.
- [ ] File yatim dan record tanpa file direkonsiliasi tanpa menghapus file di luar direktori privat aplikasi.

## 3. Skenario UAT build `.aab` di perangkat fisik

Ekstrak APK dari `app-release.aab` menggunakan `bundletool`. Uji sedikitnya dua perangkat Android fisik dari merek/versi berbeda. Tambahkan emulator atau perangkat 16 KB page-size untuk pengujian kompatibilitas native bila tersedia.

| ID | Skenario | Ekspektasi hasil | Status |
|---|---|---|---|
| **UAT-01** | Instalasi perdana dan kesiapan model STT | Bila STT menjadi bagian build, unduhan/model delivery menampilkan status, memverifikasi checksum/integritas, dapat dicoba ulang, dan inferensi berjalan tanpa jaringan setelah model tersedia. Bila STT dikeluarkan dari MVP, skenario ini ditandai tidak berlaku. | `[ ]` |
| **UAT-02** | Buat proyek presentasi, tiga cue cards, lalu ubah urutannya | Data tetap tersimpan setelah aplikasi ditutup dan dibuka kembali. | `[ ]` |
| **UAT-03** | Mode Latihan: kalibrasi → rekam → geser cue card → Pause → Resume → layar mati → Stop | Rekaman tetap berjalan sesuai lifecycle yang dirancang; notifikasi FGS dikelola dengan benar; durasi sesi dan durasi WAV sesuai definisinya. | `[ ]` |
| **UAT-04** | Analisis pascarekam | DSP menghasilkan marker yang sudah tervalidasi. Jika STT lulus gate, transkrip/WPM/kandidat filler memenuhi ambang PoC yang sudah ditetapkan; jika gagal, fallback tidak menampilkan WPM atau total filler palsu. | `[ ]` |
| **UAT-05** | Review: playback, kecepatan 0.75x–1.5x, dan marker waveform | Playback stabil; marker membawa pengguna ke waktu yang benar pada WAV. | `[ ]` |
| **UAT-06** | Evaluasi mandiri dan catatan timestamp manual | Catatan tersimpan di Room dan memilih catatan memindahkan playback ke timestamp terkait. | `[ ]` |
| **UAT-07** | Riwayat, pencarian/filter, dan hapus sesi | Hasil pencarian/filter sesuai; penghapusan melalui repository membersihkan record dan file audio fisik. | `[ ]` |

## 4. Edge case kritis

- [ ] **Izin mikrofon ditolak:** tampilkan *rationale* yang sesuai dan pintasan ke App Settings bila izin tidak dapat diminta lagi; jangan memulai perekaman.
- [ ] **Izin notifikasi ditolak (Android 13+):** bila izin mikrofon dan persyaratan microphone FGS terpenuhi, penolakan `POST_NOTIFICATIONS` tidak otomatis memblokir perekaman. Service tetap mem-post notifikasi FGS sesuai aturan sistem.
- [ ] **Microphone FGS dimulai dari background:** aplikasi tidak mencoba memulai microphone FGS dari background tanpa pengecualian yang sah; alur dimulai dari tindakan pengguna saat Activity terlihat.
- [ ] **Izin mikrofon dicabut atau microphone unavailable:** sesi dihentikan/ditangani aman dengan pesan yang jelas; file WAV tidak dibiarkan korup tanpa status.
- [ ] **Rekaman terlalu singkat atau tanpa suara:** sesi ditangani aman; tidak ada pembagian nol atau crash pada DSP/STT.
- [ ] **Panggilan telepon/audio lain masuk:** rekaman mengikuti kebijakan interupsi yang ditentukan (pause atau stop aman); playback mengikuti Audio Focus.
- [ ] **Rotasi layar/configuration change:** timer, service, dan posisi playback tidak ter-reset tanpa alasan.
- [ ] **File WAV hilang/korup:** layar menampilkan pesan aman dan tetap membuka metadata/catatan yang tersedia.
- [ ] **Koneksi terputus saat model diunduh:** status gagal jelas, unduhan parsial yang tidak valid tidak dipakai, dan retry dapat dilakukan.
- [ ] **Penyimpanan hampir penuh:** aplikasi memberi peringatan dan menangani kegagalan tulis/unduh tanpa kehilangan data yang sudah ada.
- [ ] **Pause/Resume berulang:** waktu manual Pause tidak masuk ke active session duration; marker tetap sesuai posisi relatif WAV.
- [ ] **Backup/restore:** data mengikuti kebijakan cloud backup dan device-to-device transfer yang diputuskan; uji kedua mekanisme secara terpisah.
- [ ] **Penghapusan terputus di tengah:** jalankan rekonsiliasi file dan record yatim.
- [ ] **16 KB page size:** periksa seluruh `.so` di artefak rilis, kemudian uji instalasi/eksekusi pada environment 16 KB; jangan hanya memeriksa satu library.

## 5. Bukti pengujian yang harus disimpan

Untuk setiap pengujian yang relevan, catat versi aplikasi/commit, perangkat (model, SoC, RAM, Android), versi dependency/model, kondisi jaringan, input/audio uji, hasil yang diharapkan, hasil aktual, dan bukti log/screenshot. Untuk PoC STT, catat sekurangnya WER atau CER, recall filler, resolusi timestamp, waktu inferensi/RTF, peak RAM, ukuran AAR/model/AAB, crash/ANR, serta lisensi model dan runtime.
