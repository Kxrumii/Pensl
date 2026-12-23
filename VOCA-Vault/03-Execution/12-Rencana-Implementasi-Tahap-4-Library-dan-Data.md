---
title: Rencana Implementasi Tahap 4, Library dan Data
tags: [voca, v2, rencana, tahap-4]
status: disetujui
---

# Tahap 4: Library, Data, dan Ekspor Dasar

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Aplikasi berubah dari ruang latihan menjadi pengolah audio: rekam atau impor, pilih preset, dengar A/B, ekspor, dan data pengguna v1 terbawa dengan aman.

**Architecture:** Fitur latihan dihapus. Database naik ke versi 4 (`audio_assets`, `effect_projects`). Tiap audio disimpan sebagai berkas asli plus cache PCM float 48 kHz yang bisa dibuat ulang, dan diputar serta dirender oleh `:engine`. Semua layar di tahap ini sementara secara visual (identitas baru di Tahap 6).

**Tech Stack:** Kotlin, Compose, Room 2 (versi skema 4), MediaExtractor + MediaCodec, `:engine` (C++17, Oboe), foreground service `mediaProcessing`.

**Spec:** [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]], [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]], keputusan D-085 dan D-086.

## Global Constraints

- Branch `v2/audio-editor`. Tanpa issue, tanpa PR, `main` tidak disentuh. `AGENTS.md` tidak ikut staged.
- Tanpa dependency baru dan tanpa permission baru. Dependency yang tidak terpakai boleh dibuang.
- `applicationId`, `versionCode`, dan `versionName` tidak diubah.
- Teks UI di `values` dan `values-in` sekaligus (`StringResourcesParityTest` harus hijau).
- `minSdk` 26, ABI arm64-v8a dan x86_64.
- **Jangan** menjalankan `connectedAndroidTest` untuk `:app`. Tes instrumentasi `:app` dipasang dengan `adb install -r -t` lalu dijalankan `am instrument`, sesudah minta izin.
- Tiap task diawali tes yang gagal, lalu commit sendiri.
- Verifikasi tiap task: `./gradlew --no-daemon -q :app:testDebugUnitTest :engine:testDebugUnitTest :app:assembleDebug :app:lintDebug`.

## Keputusan rancangan (dapat dikoreksi)

1. Tahap ini tidak punya kenop. Efek dipakai lewat preset: `asli`, `natural`, `podcast`, `voiceover`, `pendar`, `ruang`, `lofi`.
2. Preset buatan pengguna ditunda ke Tahap 5, karena tanpa editor belum ada yang bisa disimpan. Kolom graf tersimpan juga ditambahkan di Tahap 5 (cukup `ALTER TABLE`), jadi tahap ini hanya menyimpan `presetId` dan `nrEnabled`.
3. Rekaman v1 yang pernah diolah Studio dipetakan ke preset yang sama (dan Noise Reduction menyala bila dulu dipakai), supaya suaranya bisa didapat lagi walau berkas hasil Studio dihapus (D-086).
4. Cache PCM ada di `cacheDir`. Boleh dihapus sistem, lalu dibuat ulang dari berkas asli.
5. Sumber lebih dari dua kanal di-downmix ke stereo. Durasi impor maksimal 3 jam (batas render `AutoLevel`).
6. Ekspor tahap ini: WAV 16-bit dan M4A, stereo. Format lain di Tahap 4b.
7. Pemutaran berhenti saat aplikasi ke belakang, saat fokus audio hilang, dan saat headphone dicabut.

## Review Focus

1. Update dari v1 dengan proses dimatikan di tengah pembersihan: rekaman mentah utuh, pembersihan berlanjut di buka berikutnya, hasil Studio tidak muncul sebagai "rekaman terputus" (Task 5).
2. Impor berkas rusak, tanpa trek audio, atau kosong: pesan jelas, tanpa entri dan tanpa sisa berkas (Task 6).
3. Berkas panjang atau penyimpanan hampir penuh: ditolak sebelum decode, bisa dibatalkan, tanpa OOM (Task 6, 10).
4. Headphone dicabut atau telepon masuk saat memutar: berhenti, tidak berbunyi di speaker (Task 7).
5. Cache PCM dihapus sistem: dibuat ulang saat project dibuka (Task 6, 9).

## Struktur berkas

| Berkas (di `app/src/main/java/id/voca/audio/`) | Tugas |
|---|---|
| `core/data/local/` | entity, DAO, `VocaDatabase` versi 4, `MIGRATION_3_4` |
| `core/data/LegacyCleanup.kt` | hapus berkas latihan dan hasil Studio sesudah migrasi |
| `core/data/ProjectRepository.kt` | gabungan asset dan project: buat, ganti nama, duplikat, hapus |
| `core/audio/importer/` | `AudioImporter`, `PcmDecoder`, `PcmCacheProvider` |
| `core/audio/playback/` | `PlaybackController`, `EnginePort` |
| `core/audio/export/` | `ExportCoordinator`, `ExportService`, `Pcm16Writer` |
| `core/preset/EffectPresets.kt` | katalog preset bawaan |
| `ui/library/`, `ui/project/`, `ui/record/` | tiga layar utama |
| `engine/src/main/cpp/dsp/resampler.{h,cpp}` | resampler sinc polyphase, dipakai lagi di Tahap 4b |

---

### Task 1: Perbaikan cache Noise Reduction

**Files:** Modify `core/audio/NoiseReductionRenderer.kt`; Test `app/src/test/.../core/audio/NoiseReductionRendererTest.kt`.

**Interfaces:** Produces `NoiseReductionRenderer(engine, cacheDir, modelIdentity: (modelIndex: Int) -> String)` dan `fun pruneCache(maxBytes: Long = 1L shl 30)`.

- [ ] Tulis tes yang gagal:
  - `cache_key_changes_with_model_identity`: dua renderer dengan `modelIdentity` berbeda menghasilkan `cacheFileFor` berbeda.
  - `cache_is_mono`: sesudah `render`, `PcmCacheReader(cache).channels == 1`.
  - `non_finite_model_output_is_zeroed`: engine palsu menulis `NaN` dan `Infinity`; isi cache 0 di posisi itu.
  - `prune_removes_tmp_leftovers_and_oldest_first`: sisa `.tmp` hilang; dengan `maxBytes` sebesar satu berkas, hanya yang terbaru tersisa.
  - `storage_full_is_reported_as_io_failure`: engine melempar `IOException`, alasan `R.string.nr_io_failed_fmt`.
- [ ] Jalankan, pastikan gagal.
- [ ] Implementasikan. `AudioAnalysis.measure` dan `lastError` diberi `synchronized` di `:engine` (rawan thread).
- [ ] Jalankan verifikasi, commit `fix(app): cache Noise Reduction mono, terikat versi model, dan bisa dibersihkan`.

### Task 2: Resampler di `:engine`

**Files:** Create `engine/src/main/cpp/dsp/resampler.h`, `resampler.cpp`, `tests/resampler_test.cpp`, `engine/src/main/kotlin/id/voca/engine/AudioResampler.kt`; Modify `CMakeLists.txt`, `jni/engine_jni.cpp`, `NativeEngine.kt`.

**Interfaces:** Produces `class AudioResampler(inRate: Int, outRate: Int = 48_000, channels: Int) : AutoCloseable { fun process(interleaved: FloatArray, frames: Int): FloatArray; fun finish(): FloatArray }`.

- [ ] Tes C++ yang gagal:
  - `resampler_keeps_a_sine_clean`: sinus 1 kHz 44,1 ke 48 kHz, sisa terhadap sinus ideal di bawah -80 dB (abaikan 10 ms di tepi).
  - `resampler_output_length_matches_ratio`: selisih paling banyak 1 frame dari `n * 48000 / 44100`.
  - `resampler_is_block_size_independent`: blok 1, 7, dan 4096 menghasilkan keluaran identik.
  - `resampler_rejects_images_when_downsampling`: nada 30 kHz dari 96 kHz teredam minimal 70 dB.
  - `resampler_same_rate_is_passthrough`: keluaran identik bit demi bit.
- [ ] Jalankan `cmake --build build/engine-plain -j16 && ./build/engine-plain/engine_tests`, pastikan gagal.
- [ ] Implementasikan sinc berjendela Kaiser polyphase, lalu JNI dan pembungkus Kotlin.
- [ ] Jalankan tes host dan sanitizer, commit `feat(engine): resampler untuk impor audio`.

### Task 3: Katalog preset

**Files:** Create `core/preset/EffectPresets.kt`; Test `.../core/preset/EffectPresetsTest.kt`.

**Interfaces:** Produces:
```kotlin
data class EffectPreset(val id: String, val nameRes: Int, val studio: StudioPresetId? = null)
object EffectPresets {
    val all: List<EffectPreset>                 // asli, natural, podcast, voiceover, pendar, ruang, lofi
    fun byId(id: String): EffectPreset          // id tidak dikenal -> asli
    fun graph(preset: EffectPreset, auto: AutoLevelResult?): GraphSpec
    fun fromLegacy(dspPreset: String?): String  // NATURAL_CLEAN -> natural, dst.; null atau lain -> asli
}
```

- [ ] Tes yang gagal: semua preset lolos `GraphValidator.validate` (kosong); id unik; `asli` hanya `SOURCE` dan `OUTPUT`; `byId("x").id == "asli"`; `fromLegacy` untuk ketiga nama enum v1.
- [ ] Implementasikan. `ruang` = reverb + limiter, `lofi` = bitcrusher + filter + saturasi + limiter.
- [ ] Tambahkan `ruang` dan `lofi` ke `scripts/graf/`, render untuk didengar.
- [ ] Verifikasi, commit `feat(app): katalog preset efek bawaan`.

### Task 4: Hapus fitur latihan dan alur Studio lama

**Files:** Delete `ui/practice/`, `ui/workspace/`, `ui/pages/`, `ui/review/`, `ui/history/`, `ui/record/`, `core/canvas/`, `core/history/`, `core/audio/SyncedAbAudioPlayer.kt`, `core/audio/StudioProcessing{Pipeline,Coordinator,Service}.kt`, `core/audio/StudioMemoryGuard.kt`, dan repository latihan, beserta tes, string, rute, dan entri manifest yang terkait. Modify `ui/navigation/VocaNavGraph.kt`, `ui/home/HomeScreen.kt` (sementara: model dan pengaturan), `ui/settings/StorageSettingsScreen.kt`, `di/AppContainer.kt`.

Layar rekam baru ditulis di Task 9 dan service ekspor di Task 10, mengacu ke kode lama di riwayat git. Di antara Task 4 dan 9, aplikasi di branch ini belum bisa merekam. `MicrophoneRecordingService`, `RecordingSessionController`, dan `AudioCaptureEngine` tetap.

**Interfaces:** Consumes tidak ada. Produces aplikasi yang bisa dibangun dengan rute `home`, `models`, `settings/*`.

- [ ] Hapus berkas dan acuannya. Entity dan DAO lama dibiarkan sampai Task 5.
- [ ] `grep -rn "ui\.practice\|ui\.workspace\|ui\.pages\|ui\.review\|ui\.record\|core\.canvas\|StudioProcessing" app/src/main app/src/test` harus kosong.
- [ ] Verifikasi (termasuk `StringResourcesParityTest` dan lint `UnusedResources`), commit `refactor(app): fitur latihan dan alur Studio lama dihapus`.

### Task 5: Database versi 4 dan migrasi

**Files:** Modify `core/data/local/*`; Delete `core/data/repository/RecordingSessionRepository.kt`; Create `core/data/LegacyCleanup.kt`, `core/data/ProjectRepository.kt`, `app/schemas/.../4.json` (hasil build); Test `.../core/data/LegacyCleanupTest.kt`, `.../core/data/ProjectRepositoryTest.kt`, `app/src/androidTest/.../data/VocaMigrationTest.kt`.

**Interfaces:** Produces:
```kotlin
enum class AssetOrigin { RECORDING, IMPORT }
// audio_assets(id, origin, fileName, sampleRateHz, channelCount, durationMs, createdAt)
// effect_projects(id, assetId FK CASCADE, title, presetId, nrEnabled, createdAt, updatedAt)
// pending_deletes(fileName PRIMARY KEY)
data class ProjectItem(val id: Long, val title: String, val presetId: String, val nrEnabled: Boolean, val asset: AudioAssetEntity)
class ProjectRepository {
    fun observeAll(): Flow<List<ProjectItem>>
    suspend fun get(id: Long): ProjectItem?
    suspend fun create(origin: AssetOrigin, fileName: String, sampleRateHz: Int, channelCount: Int, durationMs: Long, title: String): Long
    suspend fun rename(id: Long, title: String); suspend fun duplicate(id: Long): Long
    suspend fun setEffect(id: Long, presetId: String, nrEnabled: Boolean)
    suspend fun delete(id: Long)   // berkas asset dihapus hanya bila tidak ada project lain yang memakainya
    suspend fun recoverOrphans(inUse: Set<String>): Int
}
class LegacyCleanup { suspend fun run() }  // pending_deletes dan folder references/, idempoten
```

- [ ] Tes migrasi (instrumentasi) yang gagal: DB versi 3 berisi project latihan, halaman, alat, satu rekaman cepat, satu rekaman ber-Studio (`PODCAST_WARM`, ada model denoiser), satu take latihan. Sesudah `MIGRATION_3_4`: 3 asset dan 3 project dengan id sama seperti rekaman asal; judul sama; project Studio berpreset `podcast` dengan `nrEnabled = 1`; `pending_deletes` berisi nama berkas Studio; tabel latihan tidak ada; `downloaded_models` utuh.
- [ ] Tes JVM yang gagal:
  - `cleanup_deletes_only_listed_files_and_references`: berkas mentah tetap ada.
  - `cleanup_resumes_after_interruption`: berkas sudah hilang tapi baris masih ada; `run()` menghapus baris tanpa galat.
  - `cleanup_ignores_path_traversal`: nama `../x` tidak menyentuh berkas di luar folder rekaman.
  - `orphan_recovery_never_revives_pending_deletes`.
  - `delete_keeps_shared_audio_until_last_project`.
- [ ] Implementasikan. `LegacyCleanup.run()` dipanggil di `VocaApplication` sebelum pemulihan rekaman terputus.
- [ ] Verifikasi JVM; tes instrumentasi dijalankan sesudah minta izin. Commit `feat(app): database versi 4 dan migrasi data v1`.

### Task 6: Impor audio

**Files:** Create `core/audio/importer/AudioImporter.kt`, `PcmDecoder.kt`, `MediaCodecDecoder.kt`, `PcmCacheProvider.kt`; Test `.../core/audio/importer/AudioImporterTest.kt`.

**Interfaces:** Consumes `AudioResampler`, `PcmCacheWriter`, `ProjectRepository.create`. Produces:
```kotlin
interface PcmDecoder { fun open(source: File): DecodeStream }           // melempar DecodeException
interface DecodeStream : Closeable { val sampleRate: Int; val channels: Int; val durationMs: Long; fun read(): FloatArray? }
sealed interface ImportResult { data class Success(val projectId: Long); data class Failure(val reason: UiText); data object Cancelled }
class AudioImporter { suspend fun import(uri: Uri, onProgress: (Float) -> Unit): ImportResult }
class PcmCacheProvider { suspend fun ensure(asset: AudioAssetEntity, onProgress: (Float) -> Unit): File }
```

- [ ] Tes yang gagal dengan decoder palsu: `six_channels_are_downmixed_to_stereo`; `mono_stays_mono`; `decode_error_leaves_no_file_and_no_row`; `empty_source_is_rejected`; `longer_than_three_hours_is_rejected`; `not_enough_space_is_rejected_before_copy` (kebutuhan = salinan + durasi × 48000 × kanal × 4 + 100 MB); `cancel_removes_partial_files`; `cache_is_rebuilt_when_missing`.
- [ ] Implementasikan. Berkas asli disalin ke `filesDir/recordings`; video hanya diambil trek audionya.
- [ ] Verifikasi, commit `feat(app): impor audio dan trek audio dari video`.

### Task 7: Pengendali pemutaran

**Files:** Create `core/audio/playback/EnginePort.kt`, `PlaybackController.kt`; Test `PlaybackControllerTest.kt`.

**Interfaces:** Produces `PlaybackController(engine: EnginePort, focus: AudioFocusPort)` dengan `load(cache: File, graph: GraphSpec)`, `play()`, `pause()`, `seek(fraction: Float)`, `setOriginal(on: Boolean)`, `onFocusLost()`, `onNoisy()`, `onStop()`, `close()`, dan `state: StateFlow<PlaybackState(playing, positionMs, durationMs, original)>`. `EnginePort` mencerminkan `AudioEngine` (`loadSource`, `setGraph`, `play`, `pause`, `seek`, `setGlobalBypass`, `stats`, `meters`).

- [ ] Tes yang gagal dengan engine palsu: `play_requests_focus_and_is_refused_without_it`; `focus_loss_noisy_and_stop_all_pause`; `seek_maps_fraction_to_frames`; `original_toggles_global_bypass`; `changing_graph_keeps_position`; `close_is_idempotent`.
- [ ] Implementasikan, termasuk penerima `ACTION_AUDIO_BECOMING_NOISY` yang hidup selama layar project.
- [ ] Verifikasi, commit `feat(app): pemutaran lewat mesin efek`.

### Task 8: Layar Library

**Files:** Create `ui/library/LibraryScreen.kt`, `LibraryViewModel.kt`; Modify navigasi (Library jadi layar awal), hapus `ui/home/`.

**Interfaces:** Consumes `ProjectRepository`, `AudioImporter`. Produces rute `library` dan `project/{id}`.

- [ ] Tes `LibraryViewModelTest` yang gagal: daftar terurut terbaru; cari tanpa memandang huruf besar-kecil; ganti nama kosong ditolak; hapus meminta konfirmasi dulu; progres impor tampil dan bisa dibatalkan.
- [ ] Implementasikan dengan komponen yang ada (`VocaComponents`), tombol rekam dan impor (`ACTION_OPEN_DOCUMENT`, `audio/*` dan `video/*`).
- [ ] Verifikasi, commit `feat(app): layar Library`.

### Task 9: Layar rekam dan layar project

**Files:** Create `ui/project/ProjectScreen.kt`, `ProjectViewModel.kt`, `ui/record/RecordScreen.kt`, `RecordViewModel.kt`.

**Interfaces:** Consumes `RecordingSessionController`, `PlaybackController`, `PcmCacheProvider`, `NoiseReductionRenderer`, `EffectPresets`, `AutoLevel`.

- [ ] Tes `RecordViewModelTest` yang gagal: berhenti membuat satu project berorigin `RECORDING`; batal tidak membuat apa pun; rekaman terputus dipulihkan sebagai project.
- [ ] Tes `ProjectViewModelTest` yang gagal: memilih preset menyimpan `presetId` dan memasang graf; preset Studio menunggu `AutoLevel` dengan status proses; menyalakan Noise Reduction memuat cache hasil olahan sebagai sumber; gagal olah mematikan lagi saklarnya dan menampilkan alasan; model belum diunduh mengarahkan ke layar model; tombol "Asli" memanggil `setOriginal`.
- [ ] Implementasikan: waveform (komponen D-062), transport, pilihan preset, saklar Noise Reduction, A/B.
- [ ] Verifikasi, commit `feat(app): layar rekam dan layar project`.

### Task 10: Ekspor dasar

**Files:** Create `core/audio/export/ExportCoordinator.kt`, `ExportService.kt`, `Pcm16Writer.kt`; Modify `core/audio/AudioExporter.kt` (stereo), manifest; Test `Pcm16WriterTest.kt`, `ExportCoordinatorTest.kt`, `ForegroundTypeTest.kt` (dihidupkan lagi).

**Interfaces:**
```kotlin
enum class ExportFormat { WAV16, M4A }
data class ExportRequest(val projectId: Long, val format: ExportFormat, val target: Uri)
class ExportCoordinator { val state: StateFlow<ExportState>; fun start(request: ExportRequest): Boolean; fun cancel() }
object Pcm16Writer { fun convert(floatWav: File, out: File) }   // float stereo -> WAV 16-bit dengan dither TPDF
```

- [ ] Tes yang gagal: `samples_are_clamped_and_dithered_within_one_lsb`; `silence_stays_within_one_lsb`; `header_sizes_match_data`; `cancel_deletes_partial_output_and_document`; `failure_reports_reason_and_deletes_output`; `second_export_is_refused_while_running`; tipe FGS `mediaProcessing` tetap (bawaan #104).
- [ ] Implementasikan: render offline (`OfflineExport.render`) ke cache, ubah ke WAV16 atau M4A, tulis ke dokumen pilihan pengguna. Notifikasi progres dengan tombol batal, dan `onTimeout`.
- [ ] Verifikasi, commit `feat(app): ekspor WAV dan M4A di latar depan`.

### Task 11: Bersih-bersih

**Files:** Modify `app/build.gradle.kts`, `gradle/libs.versions.toml`, `ui/settings/StorageSettingsScreen.kt`, `core/data/storage/AudioFileManager.kt`.

- [ ] Buang dependency yang tidak lagi dipakai (Media3, `:dsp` dari `:app` bila tidak ada acuan; modul `:dsp` tetap untuk vektor emas).
- [ ] Layar Penyimpanan menghitung rekaman, cache PCM, cache Noise Reduction, dan model; tombol hapus cache.
- [ ] Verifikasi penuh ditambah `:app:assembleRelease` dan pemeriksaan 16 KB, commit `chore(app): sisa fitur v1 dibuang`.

### Task 12: Uji di HP dan catatan

Semua langkah HP minta izin dulu.

- [ ] Bangun 1.0.0 dari commit `411fc09` di worktree sementara, pasang, buat data: rekaman cepat, rekaman ber-Studio, project latihan dengan PDF dan take.
- [ ] Pasang build V2 di atasnya (`adb install -r`). Periksa: rekaman muncul di Library dengan preset yang sesuai, data latihan dan berkas Studio hilang, tidak ada "rekaman terputus" palsu.
- [ ] Matikan paksa di tengah pembersihan sekali (`am force-stop`), buka lagi.
- [ ] Rekam, impor (WAV, MP3, M4A, satu video), ganti preset sambil memutar, A/B, cabut headphone, ekspor WAV dan M4A lalu putar di aplikasi lain.
- [ ] Tulis hasil apa adanya di [[03-Execution/06-Roadmap-V2]], perbarui arsitektur bila berubah, review akhir independen atas seluruh Tahap 4, lalu commit dan push.

## Gate Tahap 4

Data v1 pindah dengan benar di HP (atau batas verifikasinya ditulis), fitur latihan hilang bersih, alur rekam atau impor sampai ekspor jalan di HP, dan tes serta lint hijau.

## Keputusan selama eksekusi

Keputusan di luar isi rencana, beserta biayanya bila salah.

| Task | Keputusan | Bila salah |
| --- | --- | --- |
| 1 | `AudioAnalysis` tanpa `synchronized`, pesan galat sudah `thread_local` di JNI | Pesan galat bisa tertukar antarthread, hasil ukur tidak |
| 1 | Perbaikan `IOException` Sherpa tanpa tes unit karena butuh model native | Penyimpanan penuh tampil sebagai galat model |
| 4 | `StudioMemoryGuard` dipertahankan, masih dipakai adapter MossFormer | Satu berkas kecil tak terpakai |
| 4 | Pemeriksaan tipe FGS dilepas sementara dari `check_manifest.sh` sampai service ekspor terpasang | Izin tanpa service sampai Task 10 |
| 4 | `AudioExporter`, `KeepScreenOn`, `MicPermission`, dan sembilan ikon dipertahankan untuk Task 8 sampai 10 | Berkas tak terpakai |
| 5 | `recoverOrphans` mengembalikan jumlah dipulihkan dan dihapus | Tidak ada |
| 5 | Satu `LibraryDao` di `core/data/`, bukan DAO terpisah | Refactor penamaan |
| 5 | `LegacyCleanup` juga menghapus sisa `_denoised` dan `_studio` v1 | Cache Noise Reduction v1 hilang, bisa dibuat ulang |
| 5 | Hapus project mencatat `pending_deletes` dalam transaksi yang sama | Tidak ada |
| 5 | Judul kosong diisi "judul project · Take N" saat migrasi | Judul bisa diganti pengguna |
| 5 | Tombol pulihkan tidak dinonaktifkan selama berjalan, `Mutex` sudah menahan | Tidak ada |
| 6 | Berkas impor asli disimpan sebagai `import_<id>.media` | Ekspor format asli harus menebak dari isi |
| 6 | Pembatalan impor lewat `CancellationException`, tanpa `ImportResult.Cancelled` | Tambah satu cabang di UI |
| 6 | Ruang kosong dicek dua tahap, sebelum salin dan sebelum dekode | Berkas tersalin lalu ditolak |
| 7 | `EnginePort` hanya memuat posisi, meter ditambah saat canvas | Satu method tambahan |
| 8 | Urutan Library mengikuti `updatedAt`, item naik saat presetnya diubah | Ganti `ORDER BY` |
| 8 | `import()` menerima lambda supaya bisa dites di JVM, duplikat diberi "(salinan)" | Ganti tanda tangan atau teks |
| 9 | A/B "Tanpa efek" hanya melewati graf, hasil Noise Reduction tetap dipakai | Tambah sumber kering di mesin |
| 9, akhir | Noise Reduction pratinjau berjalan di layar project, tanpa foreground service | Proses yang dimatikan sistem membuat olahan diulang |
| 9 | Cache Noise Reduction di `cacheDir/nr`, ikut layar Penyimpanan | Pindah folder |
| 10 | `ExportRequest.target` bertipe `String`, ada `ExportPlanner` dan `checkCancelled` di `Pcm16Writer` | Tidak ada |
| 10 | Notifikasi ekspor memakai channel id lama | Ganti id |
| 11 | `:dsp` tetap dipakai `:app`, hanya Media3 yang dibuang | Tidak ada |
| Akhir | Rekaman lebih dari 3 jam diberi pesan, perekam berhenti di 3 jam, simpan WAV asli ditunda ke 4b | Rekaman v1 lebih dari 3 jam tidak bisa dibuka sampai 4b, berkasnya tetap ada |
| Akhir | Cache PCM dibatasi 2 GB, dibuang dari yang paling lama dibuat saat aplikasi dibuka | Project lama didekode ulang |
| Akhir | Membatalkan Noise Reduction mematikan saklar, menutup layar tidak mengubah pilihan | Ganti satu kondisi |
| Akhir | Kualitas suara, desain visual, TalkBack, baterai, dan memori belum dinilai | Ditemukan belakangan |
