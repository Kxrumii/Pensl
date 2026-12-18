---
title: "Tech Stack, Struktur Modul & Kontrak Paralel — VOCA"
tags: [voca, tech-stack, kotlin, compose, android]
status: needs-review
---

# Tech Stack, Struktur Modul & Kontrak Paralel

Kembali ke [[README|Beranda VOCA]].

## 1. Baseline Tech Stack yang Diusulkan

> [!important] Alasan memilih Kotlin native + Jetpack Compose
> Komponen utama VOCA memakai API Android yang dekat dengan platform: `AudioRecord`, microphone Foreground Service, Media3, Room, dan pustaka native `sherpa-onnx`. Kotlin native memberi integrasi langsung dan mengurangi lapisan *platform channel* yang perlu dirawat. Flutter tetap mampu membangun aplikasi semacam ini melalui plugin atau platform channel; jadi Flutter bukan mustahil atau otomatis lebih lambat. Pilihan Kotlin sebaiknya didasarkan pada kebutuhan integrasi Android dan kemampuan tim, bukan klaim bahwa Flutter tidak layak.

| Lapisan | Pilihan Teknologi Sementara | Catatan Implementasi |
|---|---|---|
| **Bahasa** | Kotlin (versi stabil yang kompatibel dengan toolchain) | Prioritaskan Kotlin untuk kode aplikasi; Java interoperability tetap boleh bila dibutuhkan library atau integrasi tertentu. |
| **SDK & Build** | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26` (usulan), **AGP minimal 8.9.1 untuk API 36** | Konfirmasi `minSdk` berdasarkan cakupan perangkat; kunci versi AGP/Gradle/JDK/Kotlin/Compose/KSP yang sudah diuji di Version Catalog. |
| **UI Framework** | **Jetpack Compose (Material 3)** + Navigation Compose | Mendukung Light/Dark Mode, `enableEdgeToEdge()`, dan *Predictive Back*. |
| **Arsitektur** | MVVM + Clean Architecture Ringan + Coroutines & `StateFlow` | Dependency Injection menggunakan **Hilt** atau Manual Service Locator yang rapi (sepakati di `VOCA-01`). |
| **Audio Capture** | Android `AudioRecord` + Custom `WavFileWriter` | PCM 16-bit, 16 kHz, Mono; berjalan di dalam `AudioRecordingService` (*Foreground Service*). |
| **Signal Processing** | Kotlin Murni (*Zero External Dependency*) | Berjalan di `Dispatchers.Default`; mudah diuji lewat JUnit tanpa emulator. |
| **On-Device STT** | **`sherpa-onnx` (kandidat runtime Android)** + model yang dipilih setelah PoC | Wajib verifikasi dukungan **16 KB page size** pada `.so` bawaan AAR. |
| **Audio Playback** | **AndroidX Media3 (`ExoPlayer`)** | Akurat untuk *seek* ke *timestamp*, kontrol kecepatan 0.75x–1.5x, dan *Audio Focus*. |
| **Database** | **Room Database** (KSP) + Kotlin Flow | Penyimpanan proyek, *cue cards*, sesi, transkrip, dan *timeline markers*. |
| **Preferences** | Jetpack DataStore (Preferences) | Menyimpan status unduhan model STT, preferensi tema, dan hasil kalibrasi. |
| **Networking (Opsional)** | OkHttp / Ktor Client bila memakai direct downloader | Hanya diperlukan bila strategi distribusi model bukan Play Asset Delivery; audit merged manifest, SDK, dan seluruh aliran jaringan sebelum menyatakan aplikasi sepenuhnya offline. |
| **Testing** | JUnit 4/5, Kotlinx Coroutines Test, Truth/AssertJ | Fokus pada unit test DSP, repository, dan durasi; WPM/kandidat filler diuji hanya bila STT lulus PoC. |

---

## 2. Struktur Paket / Modul Proyek

Untuk tim berisi 3 orang, disarankan memakai **struktur paket yang ketat** (atau 4 *Gradle modules* jika seluruh tim sudah nyaman dengan konfigurasi multi-modul Gradle) agar batas kepemilikan kode jelas dan minim *merge conflict*:

```text
com.<namatim>.voca/
├── core/
│   ├── audio/                 # [Jalur A] AudioRecord, WavFileWriter, Foreground Service, ExoPlayer
│   ├── dsp/                   # [Jalur A] NoiseCalibrator, RmsAnalyzer, VadDetector, PitchYin, FillerAcoustic
│   ├── stt/                   # [Jalur B] SherpaOnnxWrapper, ModelDownloader, LexicalFillerParser, EvaluatorEngine
│   └── data/                  # [Jalur B] Room DB, Entities, DAOs, Repositories, AudioFileManager
├── domain/
│   ├── contract/              # [Bersama di VOCA-01] Interface paralel (AudioRecorderContract, SttEngineContract)
│   └── model/                 # Domain models murni (tanpa anotasi Android/Room)
└── ui/
    ├── theme/                 # [Jalur C] Material 3 Theme, Typography, Color, Reusable Components
    ├── navigation/            # [Jalur C] NavHost & Route definitions
    ├── home/                  # [Jalur C + VM Jalur B] Daftar proyek presentasi
    ├── script/                # [Jalur C + VM Jalur B] Editor proyek & Cue Cards
    ├── practice/              # [Jalur C + Engine Jalur A] Mode Latihan (Timer, Cue Card, Waveform Live)
    ├── review/                # [Jalur C + Player A + Eval B] Playback, Canvas Waveform Anomali, Catatan Timestamp
    └── history/               # [Jalur C + VM Jalur B] Riwayat, Pencarian, Filter, Grafik Progres
```

---

## 3. Kontrak *Interface* Anti-Bottleneck (Wajib Dibuat di `VOCA-01`)

Salah satu jebakan terbesar kerja paralel adalah **Jalur C menganggur** menunggu *Audio Engine* (Jalur A) atau *STT Engine* (Jalur B) selesai. Solusinya: definisikan kontrak `interface` sejak hari pertama sehingga UI dapat dibangun dan diuji memakai implementasi `FakeAudioRecorder` dan `FakeSttEngine`.

```kotlin
// domain/contract/AudioRecorderContract.kt
enum class RecordingState { IDLE, CALIBRATING, RECORDING, PAUSED, STOPPED }

data class LiveDspMetrics(
    val normalizedAmplitude: Float = 0f,     // 0.0f .. 1.0f untuk waveform UI
    val isSilentTooLong: Boolean = false,    // true jika jeda > 1.5 detik
    val isVolumeTooLow: Boolean = false,     // true jika di bawah ambang batas bicara
    val recordedAudioDurationMs: Long = 0L,  // timeline WAV dari PCM frames
    val activeSessionDurationMs: Long = 0L   // timer target; manual Pause dihentikan sesuai keputusan produk
)

interface AudioRecorderContract {
    val state: StateFlow<RecordingState>
    val liveMetrics: StateFlow<LiveDspMetrics>

    suspend fun startCalibrationAndRecord(outputFile: File)
    fun pause()
    fun resume()
    suspend fun stopAndFinalize(): RecordingArtifact // Berisi path .wav, durasi akurat, & list marker DSP
}
```

```kotlin
// domain/contract/SttEngineContract.kt
data class SttSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class SttResult(
    val fullTranscript: String,
    val segments: List<SttSegment>,
    val processingTimeMs: Long
)

interface SttEngineContract {
    fun isModelReady(): Boolean
    suspend fun transcribe(wavFile: File, onProgress: (Float) -> Unit): Result<SttResult>
}
```


## 4. Catatan kompatibilitas platform

- Google Play mensyaratkan aplikasi baru dan update aplikasi Android biasa menargetkan **API 36** sejak 31 Agustus 2026. `compileSdk` dan `targetSdk` perlu ditetapkan sesuai target release, bukan sekadar mengikuti angka SDK yang tersedia di mesin developer.
- Minimum AGP untuk API 36 adalah **8.9.1**. Versi AGP yang lebih baru dapat digunakan, tetapi jangan menyatakan `8.10+` sebagai jaminan kompatibilitas seluruh toolchain: kunci juga versi Gradle Wrapper, JDK, Kotlin, Compose Compiler plugin, KSP, dan plugin lain dalam satu matriks yang sudah diuji.
- Untuk target Android 14/API 34 ke atas, perekaman mikrofon melalui Foreground Service harus menyatakan tipe `microphone`, permission deklaratif yang sesuai, dan permission runtime `RECORD_AUDIO` yang telah diberikan.
- `POST_NOTIFICATIONS` **bukan prasyarat untuk memulai Foreground Service**. Jika pengguna menolak izin tersebut, aplikasi tetap harus menyediakan notifikasi wajib untuk FGS; pemberitahuan FGS dapat terlihat melalui Task Manager meski tidak muncul pada notification drawer. Jangan blokir perekaman hanya karena izin notifikasi ditolak.
- Microphone Foreground Service tidak boleh dimulai sembarang dari background. Alur aman adalah pengguna menekan Mulai ketika Activity terlihat dan permission mikrofon sudah diberikan; service kemudian dapat mempertahankan capture ketika aplikasi tidak lagi terlihat sesuai aturan platform.
- Uji seluruh permission di versi Android minimum dan versi target. Jangan hanya mengandalkan emulator satu versi.

## 5. Keputusan teknis yang belum dikunci

- Hilt atau manual dependency container.
- Satu modul Gradle atau multi-module. Untuk tiga orang, package boundary yang disiplin di satu modul boleh jadi lebih ekonomis sampai tim benar-benar butuh modul Gradle terpisah.
- Versi pasti Kotlin, AGP, Gradle, Compose BOM, Room, Media3, KSP, dan `sherpa-onnx`.
- Strategi distribusi model STT dan dukungan ABI minimum.
