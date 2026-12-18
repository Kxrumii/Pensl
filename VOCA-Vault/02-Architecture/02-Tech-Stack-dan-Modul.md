---
title: "Tech stack dan struktur modul — VOCA"
type: architecture
status: needs-review
updated: 2026-12-18
tags: [voca, tech-stack, kotlin, compose, android]
---

# Tech stack dan struktur modul

Kembali ke [[README|Beranda VOCA]].

## 1. Stack yang dipakai

Nilai versi diambil dari `gradle/libs.versions.toml` dan `app/build.gradle.kts` per 18 Desember 2026.

| Lapisan | Pilihan | Catatan |
|---|---|---|
| Bahasa | Kotlin 2.2.10 | Seluruh kode aplikasi |
| Build | AGP 9.3.3, KSP 2.3.14, `compileSdk` dan `targetSdk` 36, `minSdk` 26, JDK 25 di CI | R8 aktif lewat `optimization { enable = true }`, aturan di `app/src/main/keepRules/rules.keep` |
| UI | Jetpack Compose (Material 3) dan Navigation Compose 2.9.6 | Edge-to-edge, Predictive Back (`enableOnBackInvokedCallback`). Tema Studio dan Paper di `ui/theme/`, komponen bersama di `ui/components/`, dynamic color dimatikan (D-051) |
| Arsitektur | MVVM dengan `StateFlow`, DI manual lewat `AppContainer` | Tanpa Hilt |
| Audio capture | `AudioRecord` 48 kHz mono PCM 16-bit, Foreground Service `microphone` | Lihat [[02-Architecture/01-Arsitektur-Core-Audio-dan-Mode]] |
| DSP | Modul `:dsp`, Kotlin murni | Tanpa dependency Android |
| Noise Reduction | sherpa-onnx 2.0.3 dan onnxruntime-android 1.28.2 (AAR) | Diambil lewat `scripts/fetch_native_aars.sh`, diperiksa `scripts/check_sherpa_16kb.sh` di CI |
| Playback | AndroidX Media3 ExoPlayer 1.11.1 | Pemutar A/B tersinkron di Studio |
| Database | Room 2.8.5 (KSP), skema diekspor ke `app/schemas/` | Versi database saat ini 3 (lihat [[02-Architecture/03-Skema-Database-dan-Storage]]) |
| Preferensi | DataStore Preferences 1.3.0 | Menyimpan pilihan Mode dan Tema (`appearance`) |
| Jaringan | Unduhan model Noise Reduction saja | Permission `INTERNET` hanya untuk ini |
| Tes | JUnit, kotlinx-coroutines-test, `room-testing` | Tes unit di `:app` dan `:dsp`; belum ada tes instrumentasi yang bermakna |

## 2. Struktur modul

Dua modul Gradle: `:app` (namespace `id.voca.audio`) dan `:dsp`.

```text
id.voca.audio/
├── core/
│   ├── audio/        # capture, service, pipeline Studio, denoiser, pemutar A/B, ekspor
│   │   └── model/    # katalog dan manajer model Noise Reduction
│   └── data/
│       ├── local/    # entity, DAO, database, preset bawaan
│       ├── repository/
│       └── storage/  # AudioFileManager
├── di/               # AppContainer
├── domain/model/     # model domain murni
└── ui/
    ├── navigation/   # NavHost dan rute
    ├── practice/     # beranda latihan, editor project, sesi latihan, ReferenceViewer
    ├── record/       # Studio
    ├── review/       # review hasil latihan
    ├── history/      # riwayat
    ├── models/       # pengelola model Noise Reduction
    ├── common/
    └── theme/
```

Navigasi saat ini memiliki empat tab: Latihan, Studio, Riwayat dan Model. Redesign mengubahnya menjadi tiga tab dengan Hybrid Home ([[01-Product/04-Canvas-Halaman-dan-Preset]]); tab Model menjadi pengaturan Noise Reduction (issue #3 dan #9).

## 3. Kompatibilitas platform

- Google Play mewajibkan aplikasi baru menargetkan API 36 sejak 31 Agustus 2026.
- Perekaman mikrofon lewat Foreground Service harus menyatakan tipe `microphone` dan `RECORD_AUDIO` harus sudah diberikan. Service tidak boleh dimulai dari background; pengguna menekan Mulai saat Activity terlihat.
- `POST_NOTIFICATIONS` bukan prasyarat memulai Foreground Service. Penolakannya tidak boleh memblokir perekaman.
- Semua `.so` native harus mendukung 16 KB page size. Halaman resmi Android menyebut 1 Februari 2027 sebagai batas rilis update yang tidak mendukungnya. CI memeriksa ini lewat `check_sherpa_16kb.sh`; pemeriksaan pada AAB per ABI masih harus dilakukan (issue #13).
- Uji izin pada versi Android minimum dan target, bukan hanya satu emulator.

## 4. Keputusan teknis yang belum dikunci

- Struktur penyimpanan canvas (tabel baru dan migrasi Room v1 ke v2): issue #1.
- Alat PDF di canvas: `ReferenceViewer` sudah memakai `android.graphics.pdf.PdfRenderer`, jadi tidak perlu dependency baru kecuali kebutuhan zoom atau seleksi teks menuntutnya (issue #2).
- Strategi distribusi model Noise Reduction dan hosting: issue #10.
