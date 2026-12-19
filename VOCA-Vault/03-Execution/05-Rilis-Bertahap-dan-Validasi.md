---
title: "Rilis bertahap dan validasi VOCA"
type: roadmap
status: needs-review
updated: 2026-12-19
tags: [voca, release, roadmap, quality]
---

# Rilis bertahap dan validasi VOCA

[[01-Product/03-Redesign-Ruang-Latihan|Peta redesign]] · [[06-Project-Management/02-Decision-Log|Decision Log]] · [[03-Execution/03-Roadmap-Timeline-dan-Gate|Roadmap dan gate]]

## Sasaran

**D-010, D-012, D-016, D-031 dan D-032.** VOCA harus tersedia di Google Play Production dan dapat diinstal pengguna umum paling lambat **8 Januari 2027**. Syarat tugas UAS hanya dua: aplikasi memiliki CRUD dan dirilis di Google Play. Tidak ada demo dan tidak ada kriteria perangkat uji minimum. Jalur kritisnya adalah rilis ke Play. Canvas adalah nilai tambah dan bukan syarat tugas.

> [!warning] Status per 18 Desember 2026
> Aplikasi "Apl Kelompok 2" sudah dibuat di Play Console oleh akun kampus. Akun developer kami hanya diundang untuk merilis dan tidak dapat membuat aplikasi baru. Package name ditetapkan saat unggahan pertama, jadi `applicationId` harus `app.project.kel2` sejak build pertama (D-013). Belum ada build yang diunggah. Izin akun kami untuk mengunggah dan merilis ke track pengujian dan Production belum diverifikasi.

### Strategi bertahap

1. **Build pengaman.** Aplikasi yang sudah ada (Latihan, Studio, History, Noise Reduction) dengan perbaikan ketahanan rekaman, guard memori dan `largeHeap`, dua bahasa, ikon, dan R8/16 KB. CRUD sudah ada (project, preset, sesi) dan harus terlihat jelas di build ini.
2. **Streaming Studio (#27, D-036).** Studio memproses rekaman per potongan agar rekaman 10 dan 20 menit tidak OOM. Masuk v1.0, tetapi tidak menahan build pengaman: bila belum lolos gate, batas durasi dari guard dijelaskan di listing.
3. **Canvas ringkas.** Hybrid Home, multipage, grid berbasis template, alat Timer/Text/PDF/Gambar/Audio, Linked Timer, Layout Lock dan Practice Mode, serta Session→Take sederhana.

Build pengaman dikirim ke track pengujian lebih dulu. Bila lolos verifikasi, build itu juga bisa dikirim ke Production tanpa menunggu streaming atau canvas. Keduanya menyusul sebagai pembaruan bila siap sebelum tenggat, atau menjadi v1.1.

### Jalur rilis

- Pastikan izin akun kami di Play Console (unggah, rilis ke track pengujian, rilis Production). Bila belum ada, minta pemilik akun kampus menambahkannya sebelum build pertama siap.
- Jenis dan tanggal pembuatan akun dinyatakan organisasi atau dibuat sebelum 13 November 2023, sehingga syarat 12 tester × 14 hari tidak berlaku. **Buktinya belum dicatat**; minta pemilik akun kampus membuka Detail akun dan mencatatnya. Bila ternyata syarat itu berlaku, tenggat 8 Januari tidak realistis dan rencana perlu ditinjau ulang.
- Siapkan konten listing, privasi, Data Safety, rating, audiens dan kontak sesuai build. Periksa [target API](https://support.google.com/googleplay/android-developer/answer/11926878) dan [kebijakan data pengguna](https://support.google.com/googleplay/android-developer/answer/10144311) sebelum submit. Target minimum aplikasi HP baru adalah API 36.
- Review Google tidak bisa dijamin. Jadwalkan cadangan setidaknya sepekan. Lihat [waktu review](https://support.google.com/googleplay/android-developer/answer/9859654?hl=id).
- Simpan URL listing, `versionName`, `versionCode`, tanggal rollout dan bukti instalasi dari akun pengguna umum. Lihat [[05-Release/01-Checklist-Rilis-Play-Store|checklist rilis]].

## Batas produk v1

| Area | Masuk v1 | Ditunda ke v1.1 atau lebih |
|---|---|---|
| Workspace | Hybrid Home, project lokal, autosave, multipage, grid berbasis template dengan ukuran sel diatur lewat tombol (tanpa drag bebas), Layout Lock, Practice Mode | Drag/resize bebas, Focus Mode, Split, Freeform, Undo/Redo |
| Alat | Timer, Text, PDF, Gambar, Audio, Linked Timer | Video, A–B loop, sinkronisasi media lanjutan |
| Preset | Page Preset bawaan dan pribadi, Apply as New | Smart Replace, Tool Preset, Project Preset, Configurable Sync, mode Link |
| Latihan | Timer, naskah, referensi, rekam dari canvas, kontrol sesi, Session→Take sederhana, hasil di History dan Studio | Otomatisasi, workspace Studio khusus |
| Data | Media Library dengan Copy, sesi tanpa rekaman, beberapa take | Link dengan Relink, ekspor project portabel |
| Noise Reduction | Studio dengan model yang diunduh sekali, istilah dan teks dua bahasa | Perubahan model |
| Analisis ucapan | Tidak ada | STT, WPM, filler, monotone. Lihat D-004 sampai D-007 (SUPERSEDED) |

Usulan nomor versi setelah v1 hanya untuk diskusi setelah v1 tersedia di Production.

| Versi usulan | Fokus |
|---|---|
| 1.1 | Perbaikan dari feedback, Smart Replace, Configurable Sync, mode Link, Undo/Redo |
| 1.2 | Split dan perpindahan layout |
| 1.3 | Video, audio lanjutan, A–B loop dan sinkronisasi media |
| 1.4 | Integrasi melalui Trigger dan Action |
| 1.5 | Freeform, pan, zoom, layer dan grouping |
| 1.6 | Perintah suara dan pelacakan naskah |
| 2.0 | Evaluasi node editor, Adaptive dan otomasi lanjutan |

## Skenario penerimaan

Semua butir berikut **belum diuji**. Catat build, perangkat dan hasil aktual saat tersedia. Gunakan perangkat yang tersedia dan catat model serta versi Android-nya; tidak ada syarat jumlah perangkat.

**Build pengaman**

- [ ] Rekam, matikan paksa proses saat merekam, buka lagi. Rekaman terakhir tidak hilang atau terbaca sebagai rekaman tidak lengkap.
- [ ] Pause/resume, panggilan masuk, rotasi, penyimpanan penuh. Durasi dan integritas WAV terjaga.
- [ ] Studio dengan rekaman 10 dan 20 menit. Aplikasi tidak crash karena memori (profil heap).
- [ ] CRUD terlihat dan berfungsi: buat, ubah, hapus, dan daftar project, preset dan sesi.
- [ ] Indonesia dan English. Semua teks UI mengikuti bahasa sistem, termasuk pseudo-locale `en-XA` dan teks yang dibentuk dari data.
- [ ] Noise Reduction: unduh model, verifikasi checksum, gagal jaringan, batal, ulang, hapus model.
- [ ] Build release R8 berjalan, `check_sherpa_16kb.sh` lolos, instal dari track pengujian.

**Canvas ringkas**

- [ ] Buat project dari Home dan dari canvas kosong. Tambah alat, atur ukuran sel, kunci layout, putar perangkat, buka kembali. Tidak ada rekaman otomatis.
- [ ] Satu timer 10 menit pada tiga halaman. Jeda dari halaman kedua, lanjutkan dari ketiga, hanya ada satu alarm. Uji stopwatch dan overtime.
- [ ] Apply as New pada halaman berisi dan kosong. File sumber tidak berubah.
- [ ] Baca dan gulir naskah saat layout terkunci. Latihan tanpa izin mikrofon, sesi tanpa rekaman, dua take, Quick Record tanpa project.
- [ ] Buka take dari project dan History global, proses di Studio, bandingkan A/B dan ekspor. Riwayat lama tetap terbuka.
- [ ] Impor Copy, hapus tampilan dari halaman. File di Media Library tetap ada.

## Hasil uji di HP (19 Desember 2026)

Perangkat: Infinix X6871, Android 16, satu HP fisik tanpa emulator. Build debug dari `main` ditambah PR perbaikan, dipasang baru dengan data dihapus. Dipakai mode gelap dan bahasa Inggris, lalu bahasa Indonesia untuk layar utama. Daftar skenario di atas tetap belum dicentang karena uji ini bukan pengganti skenario tersebut.

### Temuan dan penanganan

Uji menyeluruh menghasilkan 22 temuan. Hampir semuanya diperbaiki dan diuji ulang di HP.

| Kelompok | Isi | PR |
|---|---|---|
| Izin mikrofon dan Appearance | Kartu izin tergencet, izin yang ditolak permanen tidak ada pesan, status izin tidak dibaca ulang setelah kembali dari Settings, petunjuk notifikasi, label Mode terpotong | #84 |
| Alat latihan, tambah page, waveform, kedip | Text S, PDF L, dan Image S tidak terlihat atau tanpa navigasi, kartu kosong tanpa tombol aksi, page tidak bisa ditambah dari Workspace (D-061), waveform datar, empty state palsu saat membuka History dan Workspace | #86 |
| Practice Review dan rekaman pulihan | Layar masih bergaya lama, istilah teknis, label "Practice Mode" pada rekaman pulihan (D-062) | #88 |
| Portrait, cache, offline, teks | Kunci portrait (D-060), label Paused, cache pemrosesan (D-063), pesan offline dan konfirmasi hapus model (D-064), gelombang take hening, penyeragaman teks | #90 |

Dicatat tanpa diubah:

- Tipe foreground service di HiOS. Aplikasi meminta `mediaProcessing|dataSync` (0x2001), tetapi `dumpsys` di Infinix melaporkan 0x1. Belum bisa dipastikan apakah itu cara HiOS melaporkan atau tipe `mediaProcessing` tidak aktif. Perlu dicek di perangkat non-Transsion.
- Nama preset project tersimpan dalam bahasa saat dibuat dan tidak ikut berganti. Itu teks milik pengguna.

### Verifikasi lima model Noise Reduction

Bahan: dua rekaman bicara sekitar 30 detik dari pengembang. Rekaman 0801 bernoise rendah. Rekaman 0802 bernoise tinggi (noise outdoor dari YouTube yang dikeraskan). Semua model diunduh dan dijalankan dalam mode "Noise Reduction saja" di HP, jadi sepuluh proses.

Rekaman asli: pada 0801 level jeda -67,9 dBFS, bicara -43,7 dBFS, LUFS -46,3, puncak -23,7 dBFS. Pada 0802 jeda -61,1 dBFS, bicara -42,7 dBFS, LUFS -46,2, puncak -25,8 dBFS. Keduanya pelan karena capture memakai sumber `UNPROCESSED` tanpa AGC.

| Model | Penurunan level jeda 0801 / 0802 (dB) | SNR dari level bicara dan jeda 0801 / 0802 (dB) | Waktu proses 0802 (detik) |
|---|---|---|---|
| GTCRN | 22,2 / 26,4 | 44,6 / 43,7 | 5,7 |
| DPDFNet Base | 28,3 / 27,3 | 51,1 / 45,1 | 11,0 |
| DPDFNet2 48k | 26,8 / 26,0 | 50,3 / 44,1 | 22,5 |
| DPDFNet8 | 27,3 / 25,8 | 49,9 / 43,5 | 33,6 |
| MossFormer2 INT8 | 2,3 / 7,8 | 26,3 / 25,9 | 26,9 |

Yang terbukti dari angka:

- Kesepuluh proses selesai tanpa crash, NaN, atau clipping, dan durasi hasil sama dengan rekaman asli.
- Empat model selain MossFormer2 menurunkan level jeda 22 sampai 28 dB, ke sekitar -87 sampai -96 dBFS.
- MossFormer2 hanya menurunkan 2 sampai 8 dB dan jedanya tetap sekitar -70 dBFS pada kedua rekaman. Pengukuran memakai mode Noise Reduction saja tanpa DSP, jadi lantai itu berasal dari modelnya sendiri, bukan dari tahap DSP. Ini cocok dengan pengamatan bahwa pada noise rendah hasilnya tidak sesenyap model lain, sedangkan pada noise keras hasilnya tetap baik (D-052).

Perkiraan, bukan hasil dengar: setelah gain tahap Polish sekitar +30 dB, lantai MossFormer2 naik ke sekitar -40 dBFS (desis tipis), sedangkan DPDFNet8 sekitar -64 dBFS.

Batas verifikasi: hanya level yang diukur dan kualitas dengar belum dinilai (file hasil disimpan di luar repo untuk didengarkan). Dua rekaman dari satu pembicara di satu perangkat. Waktu proses 0802 termasuk sekitar 3 detik jeda pembacaan layar oleh skrip uji.

### Belum diuji

- Tema Paper, font 2,0, dan layar besar atau tablet (kunci portrait diabaikan di sana, D-060).
- Dialog jaringan berbayar, status izin mikrofon ditolak permanen di Workspace, dan rekaman pulihan yang sungguhan dari app yang dimatikan paksa (hanya tes unit).
- Bahasa Indonesia pada panel izin mikrofon dan dialog offline.
- Panggilan masuk, penyimpanan penuh, dan rekaman 10 sampai 20 menit di HP.

## Titik lanjut diskusi

1. Konfirmasi izin Play Console akun kami dan bukti jenis akun dari pemilik akun kampus.
2. Bentuk pengumpulan tugas yang diminta dosen (hanya tautan listing Play, atau ditambah repo atau laporan).
3. Transisi dari take di canvas ke Studio v1, serta perilaku Finish, Restart dan rekaman mandiri.
4. Aturan penghapusan, backup dan migrasi project lama.
