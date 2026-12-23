---
title: "Arsitektur mesin audio dan graf V2.0"
type: architecture
status: draft
updated: 2026-12-23
tags: [voca, v2, arsitektur, cpp, oboe, graf, jni]
---

# Arsitektur mesin audio dan graf V2.0

Kembali ke [[README|Beranda VOCA]]. Spesifikasi produknya di [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]]. Keputusan dasar: D-070 sampai D-076.

> [!note] Status
> Rancangan, sebagian sudah dikoreksi oleh implementasi Tahap 1 (lihat bagian 10). Bagian "Hasil spike" dari pengukuran di HP. Bagian yang belum diimplementasi (node efek, Noise Reduction, ekspor format) tetap usulan.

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

1. Saat node ditambahkan atau sumber berubah, hasilnya dirender dan disimpan sebagai cache (pola D-063). Rancangan awal memakai foreground service pemrosesan; di Tahap 4 pratinjaunya masih berjalan di layar project (bagian 14), sedangkan ekspor berjalan di foreground service.
2. Graf real-time membaca cache itu sebagai sumber.
3. Perbaikan #104 (bit `mediaProcessing` terpotong `ServiceCompat`) sudah dibawa di Tahap 2 (bagian 11).

## 5. Ekspor dan converter

- Render offline memproses graf per blok sampai sumber habis, lalu memberi waktu untuk **ekor efek** (reverb dan delay menghasilkan suara setelah masukan selesai).
- Normalisasi LUFS butuh dua lintasan, jadi dihitung `AutoLevel` dari seluruh sinyal dan diterapkan sebagai parameter Gain di graf preset, jadi pratinjau dan ekspor memakai graf yang sama (lihat bagian 11).
- Encoder WAV, FLAC, AAC, dan Opus lewat `MediaCodec` dan `MediaMuxer` (kemampuan dicek saat runtime). MP3 lewat LAME (LGPL) yang di-build sebagai `.so` terpisah dan di-link dinamis. Dependency baru butuh izin dan audit lisensi.
- Converter memakai jalur decode yang sama dengan impor dan tanpa graf efek.

## 6. Native dan rilis

- NDK r29 (`29.0.14206865`), CMake 3.22.1, Oboe 1.11.2 lewat prefab. ABI: arm64-v8a dan x86_64 saja (D-078, 23 Des 2026): `libc++_shared.so` 32-bit dari NDK beralignment `0x1000` dan tidak bisa disusun ulang, sedangkan CI menolak `.so` di bawah `0x4000`. Konsekuensinya HP 32-bit murni tidak bisa memasang V2. `:app` bergantung pada `:engine` dan hanya memaketkan dua ABI itu, sehingga library Sherpa 32-bit ikut tidak dipaketkan.
- `.so` harus sejajar 16 KB. `scripts/check_engine_16kb.sh` memeriksa AAR rilis `:engine` dan APK rilis `:app` (20 `.so` di APK, semuanya `0x4000`), dijalankan di CI. `:app` memakai `ndkVersion` yang sama dengan `:engine` supaya AGP bisa strip `.so` (APK rilis turun dari sekitar 105 MB ke 78 MB).
- Debug build tetap memakai `-O3` untuk kode native supaya pengukuran tidak menyesatkan.
- Denormal ditekan dengan flush-to-zero (FPCR bit 24 di arm64) di thread audio. Tanpa ini ekor reverb yang meluruh bisa melonjakkan CPU.

## 7. Pitch dan shimmer

Dua kandidat diuji di spike: pitch granular buatan sendiri (murah, kualitas sedang) dan Signalsmith Stretch (MIT, bergantung pada Signalsmith Linear, juga MIT). Rubber Band tidak dipakai karena lisensinya GPL atau komersial. Di Tahap 3 keduanya dipakai (D-080); rinciannya di bagian 12.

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

## 10. Implementasi Tahap 1 dan bypass global (yang berbeda dari rancangan awal)

Hasil uji ada di [[03-Execution/06-Roadmap-V2]]. Bagian ini mencatat keputusan implementasi yang mengubah atau memperjelas rancangan di atas.

- **Satu antrean pesan untuk semua serah-terima.** Graf baru, sumber baru, parameter, bypass, seek, dan loop semuanya lewat satu `SpscQueue` ke thread audio (kapasitas 1.023 pesan), jadi urutan pemanggilan di thread kontrol sama dengan urutan penerapannya. Pointer graf dan sumber dibawa di dalam pesan. Rancangan awal memakai penukaran pointer terpisah, dan itu yang menyebabkan parameter hilang untuk graf yang masih menunggu crossfade.
- **Graf yang menunggu.** Bila graf ketiga datang saat crossfade graf kedua belum selesai, graf kedua dilewati dan yang terbaru menunggu di satu slot (`parked_`). Pesan parameter dan bypass diterapkan ke graf aktif, graf masuk, dan graf yang menunggu.
- **Bypass global dan latensi.** Crossfade A/B memadukan keluaran graf dengan sumber mentah. Sumber mentah lewat ring buffer 16.384 frame dan ditunda sebesar latensi graf aktif, supaya keduanya selaras dan level tidak jatuh di tengah crossfade (tanpa ini, graf dengan Limiter di 100 Hz turun sampai −10 dB; terukur RMS terendah 0,066 vs 0,212 setelah perbaikan). Ring tidak dibersihkan saat seek atau ganti sumber karena node graf juga tidak di-reset. Batas yang diketahui: saat latensi berubah karena graf diganti, jalur kering melompat sekali dan itu hanya terdengar selama bypass menyala.
- **Pembuangan graf dan sumber lama** lewat antrean pensiun (kapasitas 2.048) yang dikosongkan thread kontrol. Memanggil `setGraph` atau `setSource` bisa gagal bila antrean pesan penuh (`GraphError::QueueFull`, atau `false` untuk sumber); pemanggil harus memeriksa.
- **Graf pertama langsung aktif** tanpa fade-in 960 frame bila `setFirstGraphImmediate(true)` (dipakai render offline dan engine real-time JNI). Tanpa itu keluaran awal tidak identik antara pratinjau dan ekspor.
- **Render offline** membuat `EngineCore` sendiri, membuang latensi graf di awal, dan menulis sampai panjang rentang ditambah ekor. WAV ditulis ke `<path>.part` lalu di-rename setelah selesai, jadi pembatalan atau galat tidak meninggalkan berkas parsial.
- **Format cache PCM** (`FXPC`): 32 byte header (magic, versi, jumlah kanal, sample rate, jumlah frame) diikuti float32 interleaved. `PcmCache` di Kotlin menulisnya lewat berkas sementara lalu rename, dan `ChunkedFileSource` memvalidasi header, ukuran berkas, dan batas jumlah frame saat dibuka.
- **Sumber file bertahap.** Thread pembaca mengisi ring 16 chunk × 8.192 frame. Seek dan loop memakai nomor generasi supaya chunk basi dibuang. Posisi di luar loop setelah seek atau `setLoop` dibungkus ke awal loop (sama seperti sumber di memori).
- **Output Oboe.** Callback hanya memanggil `renderBlock`. Penyesuaian buffer (naik satu burst per xrun baru sampai 4×) dan buka ulang stream berjalan di thread kontrol dengan polling 250 ms. Nilai buffer dan hitungan xrun bertahan antar stream. Flush-to-zero dipasang per thread callback.
- **Kontrak capture:** `enableCapture` hanya boleh dipanggil sebelum render pertama (ditolak bila stream sudah dibuka atau render sudah berjalan).
- **JNI** 31 fungsi, semuanya dibungkus `try/catch`. Handle 0 aman. Array disalin dengan `Get*ArrayRegion`. `play` memakai `started()` (bukan `running()`) supaya aman selama stream dibuka ulang.
- **Kotlin:** `AudioEngine` memakai satu kunci dan `close()` idempoten. `OfflineExport` memasang watcher pembatalan yang berjalan sinkron di thread pembatal (tidak menunggu thread Default bebas), dan menghapus berkas hasil bila dibatalkan tepat setelah render sukses.
- **Belum dikerjakan:** efek ekor yang dipertahankan antar graf (D-077 opsi a: ekor lama terpotong dalam 20 ms), prebuffer ring setelah seek, dan pembacaan xrun dari stream yang diputus Oboe sendiri.

## 11. Implementasi Tahap 2 (port DSP v1 dan Noise Reduction)

Hasil uji ada di [[03-Execution/06-Roadmap-V2]]; pemetaan tahap v1 ke node ada di [[02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction]].

- **Node dan id.** HPF 14, EQ3 15, Expander 16, De-esser 17, Kompresor 18, Limiter 19 (id 10 sampai 13 dari Tahap 1: Gain, Pan, Mix, Delay). Tabel parameter C++ dan `NodeType.kt` harus sama persis; tes perangkat `nativeParamTablesMatchKotlin` membandingkannya lewat `paramInfo`.
- **Dinamika stereo-linked.** Detektor memakai `max(|L|,|R|)` dan satu gain dipakai kedua kanal. Dengan `L == R` hasilnya identik dengan versi mono v1. State filter dan envelope bertipe `double`, keluaran `float`, tanpa `-ffast-math` dan dengan `-ffp-contract=off` supaya hasil deterministik.
- **Limiter** lookahead tetap 240 frame (5 ms) sebagai latensi node, parameter hanya langit-langit dan release; ekor 0. Kompensasi latensi graf memakai mekanisme Tahap 1.
- **Bypass global dan latensi graf.** Jalur kering (sumber mentah) lewat ring 16.384 frame dan ditunda sebesar latensi graf, supaya A/B tidak menggeser fase. Latensi yang dipakai adalah latensi graf terakhir yang dikirim thread kontrol, bukan graf yang sedang aktif; saat graf berganti dari latensi 0 ke 240 di tengah bypass, jalur kering melompat sekali.
- **Analisis bukan node.** `analysis/analyzer.{h,cpp}` mengukur LUFS (K-weighting 48 kHz, blok 400 ms, gerbang −70 dan −10 LU relatif; di bawah 400 ms tanpa gerbang seperti v1), puncak, dan noise floor (HPF 85 Hz, jendela 200 ms, persentil 10 dan 50, jendela ≤ −105 dB dibuang). `analyzeFile` membaca cache FXPC atau WAV float dalam potongan 8.192 frame. Mode mono memakai `mid = (L+R)/2` supaya hasilnya sama dengan v1.
- **AutoLevel** merender prefiks graf ke WAV sementara dan mengukurnya: (1) HPF, untuk pre-gain; (2) HPF + pre-gain bila pre-gain aktif dan ambang expander otomatis dinyalakan, untuk noise floor (v1 mengukurnya sesudah gain); (3) sampai kompresor, untuk gain normalisasi. Hasilnya mengisi parameter Gain dan Expander di `StudioPresets.graph`.
- **Noise Reduction.** `NOISE_REDUCTION` (id 40) hanya ada di Kotlin (`kotlinOnly`) dan ditolak `GraphCodec` dan C++. `GraphValidator` mewajibkan ia satu-satunya konsumen `SOURCE` dan hanya satu. `EnginePlanner.plan` melepasnya dan mengembalikan graf mesin plus permintaan render. `NoiseReductionRenderer` (di `:app`, bisa dites di JVM lewat `SpeechDenoiseEngine` palsu) menghitung `mid`, memanggil adaptor, dan menulis cache dual-mono lewat `PcmCacheWriter` (berkas sementara unik lalu rename atomik; tidak ada cache bila gagal atau dibatalkan). Kunci cache = hash jalur, `lastModified`, panjang berkas, model, batas atenuasi (hanya model DPDFNet), dan `wetMix`.
- **FGS.** `foregroundTypeFor(sdkInt)` mengembalikan `mediaProcessing or dataSync` di API 35+, `dataSync` di API 29 sampai 34, dan 0 di bawahnya; di API 35+ `startForeground` dipanggil langsung karena `ServiceCompat` memotong bit `0x2000`.
- **Build.** ABI hanya `arm64-v8a` dan `x86_64` (D-078). `:app` memakai `ndkVersion` yang sama supaya AGP bisa men-strip `.so`.

## 12. Implementasi Tahap 3 (efek kreatif)

- **Node baru** (id): saturasi 20, tremolo 21, filter 22, chorus 23, doubler 24, reverb 25, pitch granular 26, pitch Signalsmith 27, shimmer 28. Tidak ada node Split: satu keluaran boleh disambung ke banyak node.
- **Blok DSP bersama** di `dsp/`: LFO, delay fraksional, filter TPT, ducking, pembatas frekuensi wet, crossfade waktu tunda, FDN reverb, dan dua pitch shifter.
- **Pitch** dipisah jadi dua tipe node karena latensi graf dihitung saat kompilasi. Granular tanpa latensi. Signalsmith berlatensi sekitar 6.784 sampel (141 ms), dikompensasi graf, dan dibungkus FIFO 64 sampel supaya hasilnya tidak bergantung pada ukuran blok.
- **Shimmer** satu node dengan parameter `algorithm`. Pitch ada di jalur umpan balik FDN, diproses mono per 64 sampel, dengan filter 90 Hz sampai 7 kHz dan `tanh` sebagai pengaman. Gain umpan balik dikalikan `sqrt(1 - g²)`; pada arah "keduanya" gain tiap arah 0,33.
- **Waktu tunda** (delay, pre-delay reverb, doubler) berpindah lewat crossfade 40 ms, bukan ramp.
- **Ekor** tiap node dibatasi 20 detik. Render offline memudarkan 2 detik terakhir bila ekor graf mencapai batas itu.
- **Pustaka:** Signalsmith Stretch dan Linear (MIT) disalin ke `third_party/` dengan lisensinya.

## 13. Implementasi Tahap 3b (efek dasar dan shimmer)

- **Node baru** (id): phaser 29, flanger 30, vibrato 31, EQ lima band 32, lebar stereo 33, bitcrusher 34. Semuanya tanpa latensi graf.
- **Pergantian diskrit tanpa klik:** jumlah suara chorus dan jumlah tingkat phaser lewat crossfade 30 ms; jenis distorsi lewat bobot yang diramp.
- **Level wet** reverb dan shimmer dinormalkan terhadap decay, dengan pembatas lunak (puncak paling tinggi 1,98).
- **Shimmer** ditambah rentang frekuensi wet, pilihan interval (5, 7, atau 12 semitone), `holdOnly` (kilau hanya pada nada yang ditahan), dan `feed` (ekor diumpankan kembali lewat delay termodulasi). `feed` juga ada di reverb. Penguatannya sebanding `1 - g` supaya ekor tetap meluruh.
- **Chorus** sampai lima suara dengan rentang frekuensi wet; **saturasi** punya jenis lembut, overdrive asimetris, dan fuzz.
- **Preset Pendar** (Tahap 3c) menggantikan susunan "Kilau Senja": sumber, node gabungan Pendar, limiter, keluaran. Ada di `CreativePresets.pendar()` dan `scripts/graf/pendar.txt`. Node berat (`PITCH_HQ`, `SHIMMER`, `PENDAR`) paling banyak dua per graf.
- **Alat render** `engine_render` menerima `--graph <berkas>` untuk graf bercabang.

## 14. Implementasi Tahap 4 (Library dan data)

- **Data.** Room versi 4: `audio_assets` (satu baris per berkas, `fileName` unik), `effect_projects`, `pending_deletes`, `downloaded_models`. Berkas asli tidak pernah diubah; audio yang didekode ada di `cacheDir/pcm` (dibatasi 2 GB, dipangkas saat aplikasi dibuka) dan hasil Noise Reduction di `cacheDir/nr` (1 GB). Keduanya ikut dihapus bersama project terakhir yang memakai audionya.
- **Pemutaran.** `PlaybackController` memegang fokus audio dan penerima headphone dicabut selama berbunyi. Saat layar ditinggalkan atau aplikasi ke belakang, `suspendOutput` menutup stream Oboe; `play` membukanya lagi. Jumlah fungsi JNI sekarang 36.
- **Noise Reduction.** Satu render dalam satu waktu (`Mutex` di `NoiseReductionRenderer`). Project dibuka dengan audio asli dulu, lalu hasil Noise Reduction menggantikan sumbernya. Belum memakai foreground service: bila proses dimatikan saat aplikasi di belakang, olahannya diulang.
- **Ekspor.** `ExportService` (`mediaProcessing`, `dataSync` di bawah API 35). Dokumen tujuan hanya dihapus saat gagal atau batal bila baru dibuat atau sudah mulai ditimpa.
- **Batas 3 jam.** Perekam berhenti sendiri sebelum 3 jam, dan audio yang lebih panjang ditolak dengan pesan jelas.

## 15. Implementasi Tahap 4b (ekspor detail dan converter)

- **Satu jalur keluaran.** `ExportPipeline` mengambil sumber PCM (render graf untuk project, `MediaCodec` untuk berkas luar), menjalankan master native bila ada target loudness atau batas true peak, lalu menyesuaikan channel, rate, dan bit, encode, dan menulis metadata. Jalur tanpa olahan tidak lewat float 48 kHz dan tidak diberi dither, jadi WAV dan FLAC 16-bit sama persis dengan sumbernya.
- **Format.** WAV (16, 24, 32-bit float) ditulis sendiri, FLAC, AAC/M4A, dan Opus/OGG lewat `MediaCodec`, MP3 lewat LAME 3.100 di `libmp3lame.so` terpisah. Opsi yang encodernya tidak ada di perangkat disembunyikan.
- **Antrean.** `ExportCoordinator` menjalankan satu antrean di `ExportService`. Satu berkas gagal tidak menghentikan sisanya. Berkas di folder tujuan baru dibuat sesudah encode berhasil.
- **Converter.** `ui/convert`, maksimal 100 berkas sekali jalan, tanpa graf efek, audio dari video diambil track audionya saja.
- **Share.** `MainActivity` menerima `SEND` dan `SEND_MULTIPLE` untuk audio, video, dan OGG. `SharedFiles` hanya meloloskan `content://` milik aplikasi lain, lalu pengguna memilih "Olah dengan efek" atau "Ubah format saja" (D-088). Activity memakai `singleTask`.
- **Salinan asli.** Menu di Library menyalin berkas rekaman atau impor apa adanya, termasuk yang lebih dari 3 jam. Ekstensinya ditentukan dari byte awal berkas.
- **Lisensi.** Layar Tentang memuat teks LGPL, versi LAME, dan tautan ke sumber serta aturan build-nya. Tautan itu menunjuk branch `v2/audio-editor` dan harus diganti saat repo dipindah. Lisensi Oboe dan Signalsmith belum ditampilkan di aplikasi (bagian rilis, Tahap 8).

