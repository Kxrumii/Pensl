---
title: "Arsitektur mesin audio dan graf V2.0"
type: architecture
status: draft
updated: 2026-12-22
tags: [voca, v2, arsitektur, cpp, oboe, graf, jni]
---

# Arsitektur mesin audio dan graf V2.0

Kembali ke [[README|Beranda VOCA]]. Spesifikasi produknya di [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]]. Keputusan dasar: D-070 sampai D-076.

> [!note] Status
> Rancangan. Bagian "Hasil spike" diisi dari pengukuran di HP, bagian lain masih usulan dan akan dikoreksi di Tahap 1.

## 1. Prinsip

1. **Satu mesin, dua mode.** Mesin graf di C++ menjalankan mode real-time (output Oboe, untuk pratinjau) dan mode offline (loop tanpa batas waktu, untuk ekspor). Kode efeknya sama, jadi yang terdengar sama dengan yang diekspor.
2. **Callback audio tidak boleh memblokir.** Tanpa alokasi memori, kunci, I/O, atau JNI di callback. Perubahan parameter masuk lewat antrean lock-free atau nilai atomik dengan smoothing.
3. **Kotlin memegang model, C++ memegang sinyal.** Graf, validasi, undo, preset, dan UI ada di Kotlin. C++ menerima graf yang sudah valid.
4. **Stereo di dalam, mono atau stereo di luar.** Sumber mono di-upmix. Chorus, doubler, dan reverb butuh lebar stereo.

## 2. Modul

```
:app (Kotlin, Compose)
  ui/library     daftar project, rekam, impor
  ui/editor      canvas node, palet, sheet parameter, transport, A/B
  ui/convert     antrean converter batch
  ui/presets     preset bawaan dan milik pengguna
  ui/settings    tema dan skema warna, model Noise Reduction, storage, privasi
  core/graph     model graf, validasi, undo/redo, serialisasi JSON berversi
  core/engine    jembatan JNI ke :engine
  core/audio     rekam (v1), impor dan decode, Noise Reduction (v1)
  core/export    render offline, encoder, resampling, LUFS dan true peak, metadata
  core/data      Room v3: AudioAsset, Project, Preset
:engine (C++17, NDK, CMake, Oboe)
  graph executor, file source, output Oboe, render offline, node efek
:dsp (Kotlin) dipertahankan sementara sebagai acuan uji paritas, dipensiunkan setelah port selesai
```

## 3. Graf

- **Node:** id, jenis, parameter bernilai, status bypass, posisi di canvas. **Port:** masukan atau keluaran stereo. **Edge:** dari port keluaran ke port masukan.
- **Validasi** (di Kotlin, sebelum dikirim ke mesin): tanpa siklus, satu edge per port masukan (penjumlahan lewat node Mix), tipe port cocok, node Noise Reduction hanya menempel di sumber.
- **Serialisasi:** JSON dengan `graphVersion`. Migrasi antarversi ditulis eksplisit supaya preset lama tetap terbaca.
- **Eksekusi:** urutan topologis, kolam buffer, dan kompensasi latensi antarcabang paralel (pitch shifter punya latensi). Pada graf yang berubah, mesin menyiapkan graf baru di thread non-audio lalu menukarnya dengan crossfade singkat supaya tidak ada klik.
- **Umpan balik** hanya di dalam node (delay, reverb, shimmer), bukan antar node.

## 4. Noise Reduction

Model Noise Reduction (sherpa-onnx dan onnxruntime, lima model) terlalu berat untuk real-time di HP. Perannya jadi **node offline** yang hanya boleh menempel langsung di sumber:

1. Saat node ditambahkan atau sumber berubah, hasilnya dirender di foreground service pemrosesan dan disimpan sebagai cache (pola D-063).
2. Graf real-time membaca cache itu sebagai sumber.
3. Perbaikan #104 (bit `mediaProcessing` terpotong `ServiceCompat`) dibawa ke sini.

## 5. Ekspor dan converter

- Render offline memproses graf per blok sampai sumber habis, lalu memberi waktu untuk **ekor efek** (reverb dan delay menghasilkan suara setelah masukan selesai).
- Normalisasi LUFS butuh dua lintasan, jadi hanya berlaku saat ekspor. Pratinjau memakai limiter.
- Encoder WAV, FLAC, AAC, dan Opus lewat `MediaCodec` dan `MediaMuxer` (kemampuan dicek saat runtime). MP3 lewat LAME (LGPL) yang di-build sebagai `.so` terpisah dan di-link dinamis. Dependency baru butuh izin dan audit lisensi.
- Converter memakai jalur decode yang sama dengan impor dan tanpa graf efek.

## 6. Native dan rilis

- NDK r29 (`29.0.14206865`), CMake 3.22.1, Oboe 1.11.2 lewat prefab. ABI: arm64-v8a, armeabi-v7a, dan x86_64 untuk emulator (spike baru memakai dua yang pertama dan terakhir).
- `.so` harus sejajar 16 KB. Pada spike, tiga `.so` arm64 terbukti `0x4000`.
- Debug build tetap memakai `-O3` untuk kode native supaya pengukuran tidak menyesatkan.
- Denormal ditekan dengan flush-to-zero (FPCR bit 24 di arm64) di thread audio. Tanpa ini ekor reverb yang meluruh bisa melonjakkan CPU.

## 7. Pitch dan shimmer

Dua kandidat diuji di spike: pitch granular buatan sendiri (murah, kualitas sedang) dan Signalsmith Stretch (MIT, bergantung pada Signalsmith Linear, juga MIT). Rubber Band tidak dipakai karena lisensinya GPL atau komersial. Keputusan akhir menunggu hasil dengar dan beban (lihat hasil spike).

## 8. Hasil spike (Infinix X6871, Android 16, MT6895, 22 Desember 2026)

Diukur lewat `adb` dengan modul `:spike`. Angka beban dihitung dari waktu callback dibagi anggaran waktu callback (256 frame pada 48 kHz = 5,33 ms). Pengukuran lain di tempat lain belum ada. Rincian lengkap ditulis di [[02-Architecture/08-Hasil-Spike-Mesin-Real-Time]] setelah pengukuran selesai.

## 9. Risiko

| Risiko | Mitigasi |
|---|---|
| Underrun di HP murah | Buffer 2 kali burst, batas jumlah node, indikator beban di UI |
| Frekuensi CPU turun saat beban ringan sehingga callback melambat | Pengukuran dengan mikrodetik, bukan persen. ADPF diuji tapi tidak memberi beda berarti di HP uji |
| Kualitas shimmer dan pitch | Dengar langsung di HP sebelum klaim. Dua algoritma dibandingkan |
| Kompleksitas graf bebas di layar kecil | Tampilan daftar sebagai alternatif, zoom, dan snap |
| Dependency native baru (Oboe, LAME, Signalsmith) | Izin per dependency, audit lisensi, catatan di vault |
