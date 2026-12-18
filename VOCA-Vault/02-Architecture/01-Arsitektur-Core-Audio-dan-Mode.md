---
title: "Arsitektur core audio dan dua mode — VOCA"
type: architecture
status: needs-review
updated: 2026-12-18
tags: [voca, architecture, audio, dsp]
---

# Arsitektur core audio dan dua mode

Kembali ke [[README|Beranda VOCA]].

Dokumen ini menjelaskan jalur audio yang ada di kode per 18 Desember 2026. Rancangan canvas ada di [[01-Product/04-Canvas-Halaman-dan-Preset]] dan [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi]].

## 1. Dua mode, satu mesin rekam

VOCA memiliki dua mode yang memakai mesin rekam yang sama (`SessionMode.PRACTICE` dan `SessionMode.STUDIO_RECORD`):

- **Latihan.** Timer, naskah, referensi (PDF, gambar, audio) dan rekaman. Hasilnya sesi yang bisa ditinjau dan dibuka di Studio.
- **Studio.** Perekaman mandiri atau pemrosesan hasil latihan: DSP studio, Peredam Noise, perbandingan A/B dan ekspor.

`RecordingSessionController` dipakai bersama oleh kedua mode untuk start, pause, resume, stop dan cancel. `MicrophoneRecordingService` adalah Foreground Service bertipe `microphone` yang menjaga rekaman tetap berjalan saat layar mati atau aplikasi berpindah.

## 2. Alur data

```mermaid
flowchart TD
    MIC[Mikrofon] --> AR["AudioRecord<br/>PCM 16-bit, 48 kHz, mono"]
    AR --> CAP["AudioCaptureEngine<br/>Pause melewati sampel"]
    CAP --> WAV["Tulis WAV<br/>filesDir/recordings/"]
    CAP --> UI["UI Latihan<br/>timer, naskah, referensi"]
    WAV --> STOP["Stop: finalisasi WAV dan durasi dari frame PCM"]
    STOP --> AN["PracticeAudioAnalyzer<br/>waveform, durasi bicara, jeda panjang"]
    AN --> ROOM[("Room<br/>RecordingSession, TimelineMarker")]
    STOP --> REV["Review: playback, marker jeda, catatan"]
    REV --> STUDIO["Studio: StudioProcessingPipeline"]
    STUDIO --> DEN["Peredam Noise (opsional)<br/>neural network di perangkat"]
    DEN --> CHAIN["StudioDspChain<br/>HPF, expander, EQ, de-esser, kompresor, limiter"]
    CHAIN --> OUT["Hasil: WAV/M4A dan perbandingan A/B"]
```

Satu rekaman menghasilkan satu file WAV mentah (`rawAudioFileName`) dan, bila diproses di Studio, satu file hasil (`studioAudioFileName`). Durasi dihitung dari jumlah frame PCM yang tertulis ke WAV, bukan dari timer UI, supaya penanda waktu tidak meleset setelah beberapa kali pause.

## 3. Tanggung jawab per lapisan

| Lapisan | Isi | Lokasi |
|---|---|---|
| Capture | `AudioCaptureEngine`, `MicrophoneRecordingService`, `RecordingSessionController` | `app/.../core/audio/` |
| Pemrosesan | `StudioProcessingPipeline`, `SherpaSpeechDenoiser`, `SyncedAbAudioPlayer`, `AudioExporter` | `app/.../core/audio/` |
| DSP murni | `StudioDspChain`, filter, kompresor, `PracticeAudioAnalyzer` (analisis offline), `WavCodec` | modul `:dsp` |
| Data | Room, repository, `AudioFileManager` | `app/.../core/data/` |
| UI | Compose per layar, ViewModel | `app/.../ui/` |

`:dsp` adalah modul Kotlin murni tanpa dependency Android sehingga mudah diuji dengan JUnit.

## 4. Marker linimasa

Hanya tiga jenis marker yang dipakai (`ValidatedMarkerType`): `LONG_PAUSE`, `USER_NOTE` dan `SECTION_MARKER`. Marker eksperimental (kandidat filler, skor monoton) tidak ada di v1. Timestamp marker relatif terhadap WAV supaya seek selalu konsisten.

## 5. Risiko yang diketahui di jalur ini

- `cleanupOrphanRecordingFiles` menghapus WAV yang tidak ada di database. Rekaman yang terputus sebelum tercatat bisa hilang. Issue #7.
- Kegagalan memulai Foreground Service ditelan `runCatching`. Pengguna tidak mendapat umpan balik. Issue #7.
- `StudioProcessingPipeline` memuat seluruh WAV ke memori. Rekaman panjang berisiko OOM. Issue #8.
- Paket Peredam Noise MossFormer2 dihosting di repo Hugging Face pribadi, dan lisensi tiap model belum diverifikasi. Issue #10.
