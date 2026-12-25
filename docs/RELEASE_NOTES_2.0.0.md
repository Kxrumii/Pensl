# Pensl 2.0.0

Pembaruan besar dari VOCA 1.0.0: aplikasi kini bernama **Pensl** dengan mesin audio node editor real-time C++17, alur kerja 3 jalur, dan tampilan tema **Pensil** (terang) / **Kapur** (gelap). Tetap berjalan 100% offline tanpa akun, tanpa iklan, dan tanpa pelacakan.

## Perubahan utama

**Identitas dan tampilan baru**
- Nama baru **Pensl** dengan tagline `Sound sketches, right on your device.` (tetap di `app.project.kel2` untuk kelanjutan rilis tugas besar dan migrasi pengguna lama).
- Tema **Pensil** (mode terang) dan **Kapur** (mode gelap) dengan kontras chip aktif yang tegas (grafit gelap di terang, kapur terang di gelap), menggantikan tema Studio dan Paper.
- Tipografi **Architects Daughter** (judul/display) dan **Instrument Sans** (teks dan angka tabular).
- Logo, ikon UI, ikon efek, dan maskot stickman tanpa wajah (4 pose sesuai layar) dibuat dalam format vektor di Figma tanpa atribusi/metadata AI.
- Opsi **Reduce Motion** di Pengaturan Tampilan untuk mengurangi animasi dan transisi ringan pada interaksi utama.

**Mesin audio real-time (`:engine`)**
- Graf DAG C++17 + **Oboe 1.11.2** dengan **ADPF (`setPerformanceHintEnabled(true)`)** dan buffer awal 2 burst adaptif hingga 4 burst.
- Optimasi jalur DSP *bit-exact*: jalur `processMono` untuk `GranularPitch` di dalam `Shimmer`, fast-path pointer dan penyederhanaan pembagian di `FracDelay::readSixPoint`, cache offset pantulan di `ShimmerReverb`, dan cache kompensasi `drive` di `Saturation`.
- Satu mesin dipakai bersama oleh pemutaran real-time, render offline, dan konversi batch.

**Tiga jalur pakai**
- **Rekam & Rapikan Suara:** UI perekaman diperbarui (indikator status, waveform langsung, kontrol jeda/lanjut/simpan yang tidak melompat), lalu langsung masuk **Simple Mode** dengan Noise Reduction (termasuk pemilih model langsung dari Simple Mode), preset suara, waveform dengan playhead tengah, tombol loop, dan perbandingan A/B (Asli vs Hasil).
- **Audio Node Editor (Canvas):** 20+ node efek (Gain, Pan, Mix, HPF, EQ 3/5 band, Filter, Expander, De-esser, Compressor, Limiter, Saturation, Bitcrusher, Tremolo, Vibrato, Chorus, Flanger, Phaser, Doubler, Stereo Width, Delay, Reverb, Pitch granular & HQ Signalsmith, Shimmer). **Noise Reduction** tampil sebagai node nyata setelah Sumber sehingga alur dari Simple Mode terlihat langsung di Canvas. Preset **Pendar (Glow)** disusun sebagai graf multi-node (11 node).
- **Audio Converter (Batch):** ubah banyak berkas audio/video sekaligus ke **WAV**, **FLAC**, **MP3 (LAME 3.100 LGPL)**, **M4A (AAC)**, atau **Opus** (Android 10+), dengan pilihan sample rate, kanal (asli/mono/stereo), bitrate, dan metadata tag. Mendukung berkas dari menu Bagikan.
- **Beranda & tata letak landscape:** mendukung hapus banyak proyek sekaligus (multi-select tekan lama), grup proyek satu tingkat (skema Room `5 → 6`), penyesuaian sheet tambah efek / preset / ekspor menjadi dua kolom di landscape, serta dialog input ringkas (`CompactInputDialog`) supaya teks tetap terlihat di atas keyboard.
- **Audio contoh baru:** **Sketsa Terakhir** (*Last Sketch*, 23 detik, piano orisinal dengan sampel Salamander Grand Piano V3 oleh Alexander Holm, CC-BY 3.0) menggantikan *After Rain*. Notice lisensi di menu Tentang turut dilengkapi (`sherpa-onnx`, `ONNX Runtime`, AndroidX/Kotlin, dan Salamander Grand Piano V3).

**Pembersihan teknis dan keamanan**
- **Pembersihan cache LRU otomatis:** batas default cache dirapikan menjadi `300 MiB` (`pcm/`) dan `200 MiB` (`nr/`), dengan pemangkasan otomatis setelah decode/render selesai. Waktu pakai cache PCM disimpan di memori tanpa mengubah `lastModified` berkas `.fxpc` supaya kunci cache Noise Reduction tetap utuh.
- Modul eksperimen `:spike`, `FileProvider`/`file_paths.xml`, `exportsDir`, dan `captureRoomSample` yang tidak terpakai dihapus.
- URL kode sumber LGPL LAME di dialog lisensi dipin ke tag `v2.0.0`.
- Seluruh `.so` native pada `engine-release.aar` (8 pustaka) dan APK rilis (22 pustaka) sejajar halaman 16 KB (`0x4000`).

## Perubahan yang memecah dari VOCA 1.0.0

- **Migrasi data (skema Room 3 → 5 → 6):** hanya **rekaman mentah** yang dibawa ke Pensl 2.0.0. Berkas hasil olahan Studio lama masuk daftar tunggu hapus terproteksi (`pending_deletes`), dan catatan serta penilaian per rekaman dari Review v1 tidak ikut dipindahkan. Proyek lama masuk tanpa grup (`groupId = null`).
- **Arsitektur 64-bit saja:** dukungan `armeabi-v7a` (32-bit) dihapus agar seluruh library native memenuhi alignment 16 KB. Pensl 2.0.0 hanya dapat dipasang pada perangkat `arm64-v8a` dan `x86_64`.

## Verifikasi dan batas yang diketahui

- **Tes otomatis:** 310/310 tes host C++ lulus (`Release`, `ASan+UBSan`, `TSan`), **484/484 tes JVM lulus** (`69` `:dsp`, `66` `:engine`, `349` `:app`), `lintDebug` 0 error / 25 warning, `check_manifest.sh`, `check_sherpa_16kb.sh`, dan `check_engine_16kb.sh` lulus.
- **Suite emulator terisolasi (`-PisolatedTest`, `Pixel_10a` API 37.2, halaman 16 KB):** 24/24 tes berjalan lulus (`1` dilewati: `PresetPlaybackTest.measureBundledPresets`, `0` gagal) dan `scripts/check_android_journeys.py` lulus, termasuk perbaikan race condition di `EditorJourneyTest` (menunggu tombol `⋮` dan aksi editor benar-benar aktif setelah `drawWaveform`).
- **Migrasi skema 1..5 → 6 (`VocaMigrationTest`):** 8/8 tes lulus di emulator `Pixel_10a` (API 36, halaman 16 KB).
- **Perangkat fisik (Infinix X6871, Android 16, MT6896):** 17/17 tes migrasi/codec/ekspor lulus (`VocaMigrationTest`, `MediaCodecDecoderTest`, `CodecEncoderTest` termasuk Opus/MP3/FLAC/AAC/WAV, `FrozenExportTest`, dijalankan dengan `-e foreground true` agar tidak dibekukan `Usf_Hiber`).
- **Uji beban D-084 (`pendar` 600 detik):** rata-rata beban callback turun ke **59,78%** (`burst=2`) dan **37,71%** (`burst=3`), tanpa underrun pembaca berkas. Preemption paksa scheduler OS sesaat (11–32 ms) pada Infinix X6871 masih dapat memicu 1–2 xrun langka dalam 10 menit sebelum `adaptBuffer()` memulihkan stream. Enam preset ringan belum diulang 600 detik pasca-`5dc2f02`.
- **Upgrade V1 → V2:** teruji langsung APK-ke-APK dari `v1.0.0` (`versionCode=1`) ke `v2.0.0` (`versionCode=2`) di emulator `Pixel_10a` tanpa crash (skema `3 → 5`, rekaman mentah dan judul take tetap utuh).
- **Belum diuji:** perangkat Android merek lain / kelas bawah / mode hemat baterai, tablet fisik, dan evaluasi dengar Noise Reduction pada variasi rekaman bising di luar HP uji.

## Lisensi dan kredit

Hak cipta berada di tim pengembang. Kredit pihak ketiga dan tautan lisensi lengkap tersedia di [README](../README.md#tim-dan-hak-cipta) serta di menu Tentang dalam aplikasi.
