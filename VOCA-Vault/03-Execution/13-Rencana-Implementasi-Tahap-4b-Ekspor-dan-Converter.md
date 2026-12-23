---
title: Rencana Implementasi Tahap 4b, Ekspor Detail dan Converter
tags: [voca, v2, rencana, tahap-4b]
status: disetujui
---

# Tahap 4b: Ekspor Detail dan Converter Audio

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ekspor bisa dipilih format, kualitas, loudness, dan metadatanya, dan ada mode converter batch untuk mengubah format audio atau video dari mana saja.

**Architecture:** Semua keluaran lewat satu jalur: sumber PCM (hasil render graf, atau hasil dekode berkas luar), langkah master opsional di kode native (mono, gain loudness, limiter true peak), konversi rate dan bit, lalu encoder dan penulis metadata. Antrean di `ExportCoordinator` menangani satu atau banyak pekerjaan dengan foreground service yang sama.

**Tech Stack:** Kotlin, Compose, MediaCodec + MediaMuxer, `:engine` (C++17, NDK r29), LAME 3.100, DataStore, Storage Access Framework.

**Spec:** [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]] bagian 4.5, keputusan D-073, D-087, dan D-088.

## Global Constraints

- Branch `v2/audio-editor`. Tanpa issue, tanpa PR, `main` tidak disentuh. `AGENTS.md` tidak ikut staged.
- Satu-satunya dependency baru: LAME 3.100, dibangun sebagai `libmp3lame.so` terpisah (D-087). Tanpa permission baru.
- Semua `.so` sejajar 16 KB (`scripts/check_engine_16kb.sh`), ABI arm64-v8a dan x86_64, `minSdk` 26.
- `applicationId`, `versionCode`, dan `versionName` tidak diubah.
- Teks UI di `values` dan `values-in` sekaligus (`StringResourcesParityTest` harus hijau).
- Hanya audio. Video hanya sebagai sumber track audio.
- **Jangan** menjalankan `connectedAndroidTest` untuk `:app`. `adb install` dan tes di HP minta izin dulu.
- Tiap task diawali tes yang gagal, lalu commit sendiri.
- Verifikasi tiap task: `./gradlew --no-daemon -q :dsp:test :app:testDebugUnitTest :engine:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:compileDebugAndroidTestKotlin`. Task native menambah `cmake` host di `build/engine-plain` dan `./engine_tests`.

## Keputusan rancangan (dapat dikoreksi)

- Pilihan format: WAV (16, 24, 32-bit float), FLAC (16-bit), AAC/M4A, Opus/OGG (Android 10 ke atas, dan hanya bila encodernya ada), MP3.
- Loudness: tanpa (bawaan), podcast -16, streaming -14, broadcast -23 LUFS. Bila target dipilih, batas true peak bawaan -1 dBTP. Gain dijepit ±24 dB.
- Jalur tanpa olahan (converter, tanpa loudness, rate dan channel sama) tidak lewat float 48 kHz dan tidak diberi dither, supaya WAV dan FLAC 16-bit bit-exact.
- Metadata: judul, artis, album.
- Pola nama: token `{judul}`, `{preset}`, `{tanggal}`.
- Converter dibuka dari tombol di bar atas Library.
- Tampilan sementara sampai Tahap 6.

## Review Focus

1. Share berisi URI `file://` atau milik aplikasi sendiri (bisa menunjuk database) harus ditolak. Task 10.
2. Satu berkas rusak di tengah batch: sisanya tetap diproses dan laporan menyebut namanya. Task 7.
3. Target loudness pada audio senyap atau nyaris senyap: gain tidak melonjak, berkas tetap jadi. Task 1.
4. Judul berisi `/`, emoji, atau sangat panjang: nama berkas tetap sah. Task 8.
5. Penyimpanan penuh atau folder tujuan hilang di tengah batch: dokumen setengah jadi terhapus dan alasannya disebut. Task 7.

---

### Task 1: Master offline (mono, loudness, true peak)

**Files:**
- Create: `engine/src/main/cpp/offline/master.{h,cpp}`, `engine/src/main/cpp/dsp/true_peak.h`, `engine/src/main/cpp/tests/master_test.cpp`, `engine/src/main/kotlin/id/voca/engine/AudioMaster.kt`, `engine/src/test/java/id/voca/engine/AudioMasterTest.kt`
- Modify: `analysis/analyzer.{h,cpp}` (true peak, WAV float 1 channel), `jni/engine_jni.cpp`, `NativeEngine.kt`, `AnalysisResult.kt`, `CMakeLists.txt`

**Interfaces:**
- Produces: `AnalysisResult(..., truePeakDb: Double)`.
- Produces: `object AudioMaster { suspend fun process(input: File, output: File, mono: Boolean, targetLufs: Double?, ceilingDbtp: Double?): MasterResult }` dengan `data class MasterResult(val lufs: Double, val truePeakDb: Double)`. Masukan WAV float stereo 48 kHz, keluaran WAV float 48 kHz 1 atau 2 channel. Membatalkan coroutine membatalkan native dan menghapus keluaran.

- [ ] **Step 1: Tes host yang gagal** (`master_test.cpp`)
  - `true_peak_reads_intersample_peak`: sinus fs/4 berfase 45 derajat, amplitudo 1,0: sample peak -3,0 dBFS, true peak 0,0 ±0,2 dBTP.
  - `limiter_holds_ceiling`: noise burst +6 dBFS, ceiling -1: true peak keluaran ≤ -0,9 dBTP, panjang keluaran sama.
  - `limiter_leaves_quiet_signal_alone`: sinyal -20 dBFS, selisih sampel < 1e-6.
  - `mono_is_average`: L = 0,5 dan R = -0,5 menghasilkan 0; keluaran 1 channel.
- [ ] **Step 2: Tes JVM yang gagal** (`AudioMasterTest`, backend palsu)
  - `gain_reaches_target`: input -26 LUFS, target -16: gain 10 dB.
  - `second_pass_when_limiter_lowers_loudness`: ukur sesudah pass 1 = -16,8: pass 2 gain 10,8.
  - `silence_gets_no_gain`: input -Infinity: gain 0 dan proses tetap berjalan.
  - `gain_clamped`: input -60, target -16: gain 24.
- [ ] **Step 3: Implementasi.** True peak dengan oversampling 4x FIR polyphase. Limiter lookahead 1,5 ms, release 80 ms, gain sama untuk dua channel.
- [ ] **Step 4:** Tes host, TSan atau ASan sekali, dan verifikasi Gradle lulus.
- [ ] **Step 5: Commit** `feat(engine): master offline untuk loudness dan true peak`

### Task 2: LAME dan encoder MP3

**Files:**
- Create: `engine/src/main/cpp/third_party/lame/` (`libmp3lame/*.{c,h}`, `include/lame.h`, `config.h`, `COPYING`, `LICENSE`, `README.voca.md`), `engine/src/main/cpp/jni/mp3_jni.cpp`, `engine/src/main/cpp/tests/mp3_test.cpp`, `engine/src/main/kotlin/id/voca/engine/Mp3Encoder.kt`
- Modify: `CMakeLists.txt`, `NativeEngine.kt`

**Interfaces:**
- Produces: `class Mp3Encoder(sampleRate: Int, channels: Int, bitrateKbps: Int, vbrQuality: Int? = null) : AutoCloseable` dengan `encode(interleaved: FloatArray, frames: Int): ByteArray`, `finish(): ByteArray`, `headerFrame(): ByteArray` (frame Xing/LAME yang ditulis ulang di awal berkas).

- [ ] **Step 1:** Unduh `lame-3.100.tar.gz` dari `downloads.sourceforge.net/project/lame` ke folder kosong di scratchpad, pastikan 1.524.133 byte, catat SHA-256 di `README.voca.md`, ekstrak, salin hanya berkas yang diperlukan.
- [ ] **Step 2: Tes host yang gagal** (`mp3_test.cpp`): satu detik sinus stereo 48 kHz CBR 192 menghasilkan 24.000 byte ±10%, header frame pertama diawali `0xFF` dengan indeks bitrate 192; mono VBR 2 menghasilkan lebih dari 0 byte dan `finish` tidak gagal.
- [ ] **Step 3: Implementasi.** `add_library(mp3lame SHARED ...)`, `engine` menaut secara dinamis. Masukan float lewat `lame_encode_buffer_interleaved_ieee_float`.
- [ ] **Step 4:** Tes host lulus, `:engine:assembleRelease` memuat `libmp3lame.so`, `check_engine_16kb.sh` lulus.
- [ ] **Step 5: Commit** `feat(engine): encoder MP3 dengan LAME 3.100`

### Task 3: Model setelan ekspor

**Files:**
- Create: `app/src/main/java/id/voca/audio/core/audio/export/ExportSettings.kt`, test `ExportSettingsTest.kt`

**Interfaces:**
- Produces:
  - `enum class ExportCodec(extension, mimeType) { WAV, FLAC, AAC, OPUS, MP3 }` (menggantikan `ExportFormat`).
  - `enum class BitDepth { PCM16, PCM24, FLOAT32 }`, `enum class LoudnessTarget(lufs: Double?) { NONE, PODCAST, STREAMING, BROADCAST }`.
  - `data class ExportSettings(codec, bitDepth = PCM16, sampleRateHz = 48_000 (0 = sama dengan sumber), mono = false, bitrateKbps = 192, vbrQuality: Int? = null, loudness = NONE, ceilingDbtp: Double? = null)`.
  - `object ExportOptions { fun sampleRates(codec): List<Int>; fun bitrates(codec): List<Int>; fun bitDepths(codec): List<BitDepth>; fun normalize(settings): ExportSettings; fun codecs(sdkInt, hasEncoder: (String) -> Boolean): List<ExportCodec> }`.

- [ ] **Step 1: Tes yang gagal:** rate WAV dan FLAC 22050/44100/48000/96000, AAC dan MP3 44100/48000, Opus 48000; bitrate AAC 96/128/192/256/320, Opus 64/96/128/192, MP3 128/192/256/320; `normalize` mengganti Opus 44100 jadi 48000 dan FLAC float jadi PCM16; `codecs(28, ...)` tanpa Opus; target loudness tanpa ceiling diberi -1,0.
- [ ] **Step 2: Implementasi, lalu tes lulus.**
- [ ] **Step 3: Commit** `feat(app): model setelan ekspor per format`

### Task 4: Sumber PCM, konversi, dan penulis WAV

**Files:**
- Create: `core/audio/export/PcmSource.kt`, `core/audio/export/WavWriter.kt`, test keduanya
- Delete: `Pcm16Writer.kt` (perilakunya pindah ke `WavWriter`, tesnya ikut dipindah)

**Interfaces:**
- Consumes: `AudioResampler`, `PcmDecoder`.
- Produces:
  - `interface PcmSource : Closeable { val sampleRate: Int; val channels: Int; val totalFrames: Long; fun read(buffer: FloatArray): Int }`.
  - `WavPcmSource(file)`, `DecoderPcmSource(stream)`, `PcmSource.downmixed()`, `PcmSource.resampled(rate, factory)`.
  - `data class AudioMetadata(title: String, artist: String = "", album: String = "")`.
  - `object WavWriter { fun write(source, out: File, depth: BitDepth, dither: Boolean, metadata: AudioMetadata?, onProgress, checkCancelled) }`.

- [ ] **Step 1: Tes yang gagal:** WAV 16-bit dengan `dither = false` identik byte data-nya; PCM24 menulis 3 byte per sampel dan sampel 0,5 jadi `00 00 40`; FLOAT32 berkode format 3; chunk `LIST/INFO` berisi `INAM`, `IART`, `IPRD` dan ukuran RIFF benar; `downmixed` merata-rata; `resampled` memakai factory palsu dan memanggil `finish` sekali.
- [ ] **Step 2: Implementasi, lalu tes lulus.**
- [ ] **Step 3: Commit** `feat(app): sumber PCM dan penulis WAV 16, 24, dan float`

### Task 5: Encoder AAC, FLAC, Opus

**Files:**
- Create: `core/audio/export/CodecEncoder.kt`, `app/src/androidTest/.../export/CodecEncoderTest.kt`
- Modify: `core/audio/AudioExporter.kt` (encodeM4a pindah), `M4aExportTest.kt`

**Interfaces:**
- Consumes: `PcmSource`, `ExportSettings`, `Mp3Encoder`.
- Produces: `class AudioEncoder { suspend fun encode(source: PcmSource, out: File, settings: ExportSettings, metadata: AudioMetadata?, onProgress: (Float) -> Unit) }` untuk semua codec (WAV lewat `WavWriter`, MP3 lewat `Mp3Encoder`), dan `fun hasEncoder(mime: String): Boolean`.

- [ ] **Step 1: Tes instrumentasi yang gagal:** tiap codec dari sinus stereo 2 detik bisa dibaca `MediaExtractor` dengan rate, channel, dan durasi ±0,1 detik yang benar; FLAC yang didekode sama persis dengan masukan 16-bit; Opus dilewati bila API < 29.
- [ ] **Step 2: Tes JVM yang gagal:** pemilihan jalur per codec dengan encoder palsu.
- [ ] **Step 3: Implementasi.** AAC ke MPEG-4, Opus ke OGG, FLAC ditulis langsung dari `csd-0` dan frame.
- [ ] **Step 4:** Verifikasi Gradle lulus. Tes instrumentasi dijalankan di Task 12.
- [ ] **Step 5: Commit** `feat(app): encoder AAC, FLAC, Opus, dan MP3`

### Task 6: Metadata FLAC, M4A, Opus, MP3

**Files:**
- Create: `core/audio/export/tags/{Id3Tag,FlacTags,Mp4Tags,OpusTags}.kt` beserta tesnya
- Modify: `CodecEncoder.kt`

**Interfaces:**
- Produces: `Id3Tag.bytes(metadata): ByteArray` (ID3v2.3, UTF-16), `FlacTags.write(file, metadata, totalFrames)`, `Mp4Tags.write(file, metadata)`, `OpusTags.write(file, metadata)`.

- [ ] **Step 1: Tes yang gagal** dengan kontainer buatan: ID3 berukuran syncsafe benar dan memuat `TIT2`; FLAC mendapat blok `VORBIS_COMMENT` sesudah STREAMINFO, bendera blok terakhir pindah, total sampel terisi; MP4 mendapat `moov/udta/meta/ilst` dan offset `stco` digeser bila `moov` mendahului `mdat`; OGG: halaman tag diganti dengan CRC yang cocok (diperiksa tes dengan hitungan sendiri) dan halaman audio tidak berubah; judul dengan emoji utuh.
- [ ] **Step 2: Implementasi, lalu tes lulus.** Berkas yang susunannya tidak dikenali dibiarkan tanpa tag, bukan dirusak.
- [ ] **Step 3: Commit** `feat(app): metadata judul, artis, dan album di hasil ekspor`

### Task 7: Antrean ekspor dan jalur pipeline

**Files:**
- Modify: `ExportCoordinator.kt`, `ExportPlanner.kt`, `ExportService.kt`, `AppContainer.kt`, `ProjectViewModel.kt`
- Create: `core/audio/export/ExportPipeline.kt`, test `ExportPipelineTest.kt`; perbarui `ExportCoordinatorTest.kt`

**Interfaces:**
- Consumes: Task 1 sampai 6.
- Produces:
  - `sealed interface JobSource { data class Project(val id: Long); data class External(val uri: String, val displayName: String) }`
  - `sealed interface JobTarget { data class Document(val uri: String); data class Folder(val treeUri: String, val fileName: String) }`
  - `data class ExportJob(source: JobSource, settings: ExportSettings, target: JobTarget, metadata: AudioMetadata)`
  - `ExportCoordinator.start(jobs: List<ExportJob>): Boolean`
  - `ExportState.Running(label: String, index: Int, count: Int, progress: Float)`, `ExportState.Done(results: List<JobResult>)`, `data class JobResult(name: String, failure: UiText?)`
  - `ExportTarget.create(treeUri: String, fileName: String, mimeType: String): String`

- [ ] **Step 1: Tes yang gagal:** tiga pekerjaan dengan yang kedua gagal menghasilkan 2 sukses, 1 gagal bernama; batal di pekerjaan kedua menyisakan hasil pertama, menghapus dokumen kedua, dan tidak membuat yang ketiga; `create` yang gagal (folder hilang) jadi kegagalan pekerjaan itu; ruang habis memberi `export_no_space` dan menghapus dokumen setengah jadi; pekerjaan `External` tanpa loudness dengan rate sama tidak memanggil master.
- [ ] **Step 2: Implementasi.** Pipeline project: rencana, render, master bila perlu, konversi, encode. Pipeline luar: dekode, master lewat WAV sementara hanya bila perlu, encode. URI sumber dan folder dioper ke service lewat `ClipData` dengan `FLAG_GRANT_READ_URI_PERMISSION`.
- [ ] **Step 3:** Semua tes lama ekspor tetap hijau.
- [ ] **Step 4: Commit** `feat(app): antrean ekspor untuk banyak berkas`

### Task 8: Lembar ekspor, pola nama, dan preset ekspor

**Files:**
- Modify: `ui/project/ExportSection.kt` (jadi lembar lengkap), `ProjectViewModel.kt`, strings
- Create: `core/audio/export/FileNamePattern.kt`, `core/settings/ExportPreferences.kt`, `ui/export/ExportSettingsForm.kt` (dipakai juga converter), tes

**Interfaces:**
- Produces: `FileNamePattern.apply(pattern, title, preset, date: LocalDate): String`; `data class ExportPreset(name, settings)`; `ExportPreferences { val presets: Flow<List<ExportPreset>>; val lastSettings: Flow<ExportSettings>; val namePattern: Flow<String>; suspend fun save(...); suspend fun delete(name) }`; `@Composable ExportSettingsForm(settings, codecs, onChange)`.

- [ ] **Step 1: Tes yang gagal:** `{judul} - {preset} {tanggal}` terisi; `/\:*?"<>|` jadi `-`; judul 500 karakter dipotong ke 120 tanpa memutus emoji; hasil kosong jadi `audio`; preset bawaan (Cepat M4A 192, Podcast MP3 128 mono -16, Arsip FLAC) tidak bisa dihapus; preset buatan tersimpan dan terbaca ulang.
- [ ] **Step 2: Implementasi.** Format, preset, dan tombol Simpan tampil; rate, bit, channel, loudness, true peak, metadata, dan pola nama di bagian "Lanjutan".
- [ ] **Step 3: Commit** `feat(app): pilihan format, kualitas, dan preset ekspor`

### Task 9: Layar converter

**Files:**
- Create: `ui/convert/ConvertScreen.kt`, `ui/convert/ConvertViewModel.kt`, tes
- Modify: `VocaNavGraph.kt`, `LibraryScreen.kt`, strings

**Interfaces:**
- Consumes: `ExportCoordinator.start`, `ExportSettingsForm`.
- Produces: `ConvertViewModel.add(files: List<ConvertFile>)`, `ConvertFile(uri, displayName)`.

- [ ] **Step 1: Tes yang gagal:** tambah dan buang berkas tanpa duplikat URI; Mulai aktif hanya bila ada berkas dan folder; nama keluaran yang sama di satu batch diberi angka; laporan akhir memuat yang gagal beserta alasannya.
- [ ] **Step 2: Implementasi.** `OpenMultipleDocuments` (`audio/*`, `video/*`), `OpenDocumentTree`, progres per berkas, Batal, laporan.
- [ ] **Step 3: Commit** `feat(app): converter audio batch`

### Task 10: Terima berkas lewat Share

**Files:**
- Modify: `AndroidManifest.xml` (intent-filter `SEND` dan `SEND_MULTIPLE` untuk `audio/*` dan `video/*`, `launchMode="singleTask"`), `MainActivity.kt`, `VocaNavGraph.kt`, `LibraryViewModel.kt`, strings
- Create: `core/audio/importer/SharedFiles.kt`, tes

**Interfaces:**
- Produces: `SharedFiles.accept(uris: List<String>, ownAuthorities: Set<String>): List<String>`; `LibraryViewModel.importAll(...)`.

- [ ] **Step 1: Tes yang gagal:** hanya `content://` yang diterima; `file://`, skema lain, dan authority aplikasi sendiri ditolak; lebih dari 100 berkas dipotong; impor banyak berkas melanjutkan sesudah satu gagal.
- [ ] **Step 2: Implementasi.** Dialog "Olah dengan efek" atau "Ubah format saja" (D-088). Share yang datang saat antrean berjalan menunggu di layar converter.
- [ ] **Step 3:** `bash scripts/check_manifest.sh` lulus pada APK release.
- [ ] **Step 4: Commit** `feat(app): terima audio dan video lewat Share`

### Task 11: Simpan salinan asli

**Files:**
- Modify: `LibraryScreen.kt`, `LibraryViewModel.kt`, `ProjectViewModel.kt`, strings, tes

**Interfaces:**
- Produces: `LibraryViewModel.saveOriginal(id: Long, targetUri: String)`.

- [ ] **Step 1: Tes yang gagal:** menu item menyalin berkas asli byte demi byte, termasuk rekaman lebih dari 3 jam yang tidak bisa dibuka; pesan `project_too_long` menyebut jalan ini.
- [ ] **Step 2: Implementasi, lalu tes lulus.**
- [ ] **Step 3: Commit** `feat(app): simpan salinan asli rekaman`

### Task 12: Lisensi, dokumentasi, dan uji di HP

**Files:**
- Modify: `AboutSettingsScreen.kt`, strings, `docs` lisensi pihak ketiga di vault, `06-Roadmap-V2.md`, arsitektur, `.github/workflows/android-ci.yml` bila perlu

- [ ] **Step 1:** Layar Tentang menampilkan lisensi LGPL LAME, versinya, dan cara memperoleh serta membangun ulang sumbernya.
- [ ] **Step 2:** Verifikasi penuh: tes JVM, tes host, lint, build rilis, `check_manifest.sh`, `check_engine_16kb.sh`, `check_sherpa_16kb.sh`.
- [ ] **Step 3: Uji di HP (minta izin dulu):** tes instrumentasi, ekspor tiap format lalu didekode dan diukur (durasi, rate, channel, LUFS ±0,5 LU, true peak), batch 5 berkas campuran dengan 1 rusak dan 1 video, Share dari pengelola berkas.
- [ ] **Step 4:** Catat hasil dan batasnya di vault. Uji dengar dan pemutar lain masuk daftar uji manual v2.0.0.
- [ ] **Step 5: Commit** `docs(vault): hasil Tahap 4b`
