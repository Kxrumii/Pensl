---
title: "Spesifikasi V2.0: Pengolah Efek Audio"
type: product
status: draft
updated: 2026-12-22
tags: [voca, v2, produk, efek, node-editor, converter]
---

# Spesifikasi V2.0: Pengolah Efek Audio

Kembali ke [[README|Beranda VOCA]].

> [!note] Cakupan dokumen
> Arah V2.0 diputuskan di [[06-Project-Management/02-Decision-Log|Decision Log]] (D-070 sampai D-076). Dokumen ini menerjemahkan keputusan itu jadi spesifikasi produk. Ide awalnya ada di [[07-Eksplorasi/01-Ide-Rekam-dan-Olah-Audio-Efek-Canvas-Node-dan-Tema-Pensil|eksplorasi ide]]. Bagian yang bertanda **usulan** belum disetujui. Nama aplikasi dan nama tampilan efek belum ada (brand baru, Tahap 6).

## 1. Intent

V1 (VOCA 1.0.0) berupa ruang latihan bicara. V2.0 berganti arah menjadi **pengolah efek audio di HP**: audio masuk, lewat graf efek yang disusun sendiri di canvas node, didengar langsung, lalu diekspor. Rujukan terbesar adalah plugin Purpl (tinyant), tapi hanya sebagai rasa dan prinsip. Daya tarik Purpl ada di identitas dan cara penyajian, bukan daftar fiturnya. Nama kontrol, gambar, dan tata letaknya tidak disalin.

Celah posisi: aplikasi audio di Android umumnya editor atau DAW umum dengan tampilan fungsional. Belum ada yang menggabungkan node editor, efek kreatif ala plugin, identitas gambar tangan, dan pemrosesan penuh di perangkat tanpa akun (riset ringan 22 Desember 2026, belum sistematis).

## 2. Tujuan, non-tujuan, dan anti-tujuan

**Tujuan**
- Audio bisa disusun lewat graf efek dan efeknya terdengar seketika saat kenop diputar.
- Hasil ekspor terdengar sama dengan pratinjau.
- Tetap berjalan sepenuhnya di perangkat, tanpa akun, iklan, atau analytics.
- Identitas visual yang khas (pensil atau gambar tangan) tanpa mengorbankan keterbacaan.

**Non-tujuan**
- Memotong, trim, menggabung klip, atau multitrack.
- Monitoring efek saat merekam (latensi tidak terjamin di HP murah).
- Konversi atau editing video. Video hanya sumber track audio.
- Berbagi preset online, akun, atau sinkronisasi cloud.

**Anti-tujuan** (dianggap gagal walau secara teknis jalan)
- Suara putus-putus atau klik saat kenop diputar.
- Hasil ekspor berbeda dari yang didengar di pratinjau.
- Terlihat seperti tiruan Purpl.
- Node editor yang tidak bisa dipakai di layar 6 inci atau dengan TalkBack.

## 3. Alur pengguna

1. **Library:** daftar project. Dari sini merekam, mengimpor file, atau membuka project.
2. **Editor:** audio dimuat, canvas node menampilkan graf. Pengguna menambah node dari palet, menarik kabel, memutar kenop, menekan play, membandingkan A/B, lalu undo atau redo bila perlu.
3. **Ekspor:** pilih format dan pengaturan, proses di latar dengan notifikasi progres, simpan ke folder pilihan.
4. **Converter:** mode terpisah untuk mengubah format banyak file tanpa efek.

## 4. Fitur

### 4.1 Sumber audio
- Rekam di aplikasi (mesin rekam v1 dipakai ulang: pemulihan rekaman terputus, peringatan mic dibisukan).
- Impor WAV, MP3, M4A, OGG, FLAC lewat pemilih file.
- Ambil track audio dari video (MP4, MKV, WebM).
- Terima file dari aplikasi lain lewat Share.

### 4.2 Node dan graf
- Node bebas dengan kabel. Cabang paralel dan Mix diperbolehkan. Tanpa siklus; umpan balik hanya ada di dalam node (delay, reverb, shimmer).
- Canvas bisa digeser dan di-zoom. Kabel dibuat dengan menarik dari port. Sambungan yang tidak valid ditolak dengan pesan jelas.
- Undo dan redo untuk semua perubahan graf dan parameter.
- **Tampilan daftar** sebagai alternatif aksesibilitas: node dalam urutan proses, sambungan dideskripsikan, tombol hubungkan, putuskan, naik, turun.
- Bypass per node dan bypass A/B global tanpa klik atau lonjakan level.

### 4.3 Efek
Wajib untuk 2.0 (D-071):

| Kelompok | Node |
|---|---|
| Dasar (dari v1) | High-pass, expander atau gate, EQ 3 band, de-esser, kompresor, limiter, Gain dan Pan, Mix. Percabangan tidak butuh node: satu keluaran boleh disambung ke banyak node |
| Modulasi | Chorus, doubler, tremolo |
| Ruang | Delay atau echo (ping-pong, umpan balik), reverb FDN, shimmer |
| Warna | Saturasi (opsional hanya di sinyal wet), filter dengan LFO |
| Pitch | Pitch shift, dua pilihan: ringan (granular) dan halus (Signalsmith), dipakai juga di jalur shimmer (D-080) |
| Offline | Noise Reduction (lima model dari v1), hanya menempel langsung di sumber |

Aturan umum: mix wet atau dry per node. Fitur khas plugin yang berlaku umum (ducking wet, saturasi hanya di wet, batas frekuensi wet) boleh dipakai, tapi namanya dibuat sendiri.

Noise Reduction bukan node real-time: hasilnya dirender lalu di-cache, dan graf real-time membaca cache itu (lihat [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]]).

### 4.4 Preset
Simpan graf sebagai preset, termasuk preset bawaan per kategori (usulan: vokal bersih, podcast, dreamy, lo-fi, robot). Format preset berversi. Preset v1 (natural, podcast, voiceover) dipetakan jadi preset graf.

### 4.5 Ekspor detail dan converter audio (D-073)
- Format: WAV 16, 24, dan 32-bit float, FLAC, AAC atau M4A (bitrate), Opus atau OGG (Android 10 ke atas), MP3 lewat LAME.
- Sample rate, mono atau stereo, dither saat turun ke 16-bit, target loudness (usulan: podcast -16, streaming -14, broadcast -23 LUFS, atau tanpa), batas true peak, metadata, pola nama file, dan preset ekspor.
- Converter: pilih banyak file, pilih format, antrean batch di latar dengan progres per file, batal, lanjut setelah gagal, dan laporan akhir.

### 4.6 Tema dan identitas (D-074)
Gaya pensil atau gambar tangan dengan beberapa skema warna terang dan gelap. Font tulisan tangan hanya untuk judul dan label; teks bacaan memakai font yang jelas. Kontrol diberi nama evokatif dengan keterangan teknis kecil di bawahnya (dua bahasa). Maskot dan narator dibahas di tahap brand.

### 4.7 Bahasa
Indonesia dan English, mengikuti bahasa sistem (seperti v1).

## 5. Data v1

Bila V2.0 dirilis sebagai update `app.project.kel2` (keputusan listing masih terbuka, D-075): rekaman dan take v1 dimigrasi jadi audio di Library, dan data latihan (halaman, teks, PDF, gambar, marker) dihapus. Catatan rilis harus menjelaskannya. Bila V2.0 dirilis sebagai aplikasi baru, migrasi tidak dibutuhkan tapi kodenya tetap disiapkan sampai keputusan final.

## 6. Syarat rilis 2.0

- Gate semua tahap di [[03-Execution/06-Roadmap-V2]] lolos.
- Diuji di HP fisik (Infinix X6871) dan emulator, termasuk TalkBack, skala font 2,0, dan reduced motion.
- Video promosi satu scene (D-076) selesai.
- Privasi: tidak mengumpulkan data. Satu-satunya jaringan adalah unduhan model Noise Reduction.

## 7. Pertanyaan terbuka

1. Nama aplikasi, logo, dan maskot (dipilih user dari kandidat, Tahap 6).
2. Listing Play: update `app.project.kel2` atau aplikasi baru (Gate R, D-075).
3. Jumlah node maksimum per graf (ditentukan dari hasil spike dan pengukuran Tahap 1).
4. Nama tampilan dan penjelasan tiap efek (dua bahasa).
5. Lisensi repo baru (D-067 masih terbuka untuk VOCA).
