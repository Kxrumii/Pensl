---
title: "Pembagian Tim & 3 Jalur Kerja Paralel — VOCA"
tags: [voca, team, workflow, responsibility]
status: draft
---

# Pembagian Tim & Skema 3 Jalur Kerja Paralel

Kembali ke [[README|Beranda VOCA]].

**Anggota Tim:** seluruh anggota tim *(Penetapan Assignee final disepakati pada rapat kick-off tim).*

**Kolaborasi GitHub:** Setiap pekerjaan ditautkan ke GitHub Issue dan dikerjakan dalam branch/PR khusus issue tersebut. Semua PR diarahkan langsung ke `main` dan menggunakan Squash and Merge sesuai [[03-Execution/04-Git-Workflow-dan-Standar-Kode]].

---

## 1. Aturan Kolaborasi yang Diusulkan

Pada draf lama, kepemilikan layar UI antara Jalur B dan Jalur C sempat tumpang tindih. Untuk mengurangi konflik merge, rancangan awal membagi kepemilikan seperti berikut. Ini belum menjadi penetapan assignee; sesuaikan setelah melihat kapasitas dan kemampuan aktual tiap anggota:
1. **Jalur C memegang 100% kode Compose UI (Screen & Component)** agar gaya visual, *edge-to-edge*, dan *design system* seragam.
2. **Jalur A & Jalur B bertanggung jawab pada Engine, Repository, dan ViewModel/State** sesuai domainnya, lalu mengekspos `StateFlow` yang bersih untuk dikonsumsi oleh layar buatan Jalur C.
3. **Kontrak `interface` (`VOCA-01`) wajib selesai di Minggu 1** agar Jalur C bisa langsung menyusun UI dengan *fake data* tanpa menunggu Jalur A/B rampung.

---

## 2. Rincian 3 Jalur Kerja Paralel

### Jalur A — Core Audio, DSP, Playback & Release Engineering
* **Fokus Utama:** Semua hal yang menyentuh perangkat keras audio, pemrosesan sinyal suara, serta *build pipeline* rilis Play Store.
* **Tanggung Jawab:**
  * Setup awal repositori, Gradle Version Catalog, AGP + SDK 36, dan kontrak *interface* (`VOCA-01`).
  * `AudioRecord` (PCM 16 kHz Mono), `WavFileWriter`, izin `RECORD_AUDIO`, deklarasi microphone FGS, dan `AudioRecordingService` (`VOCA-05`). `POST_NOTIFICATIONS` diminta secara kontekstual, bukan syarat memulai rekaman.
  * Mesin DSP Kotlin: kalibrasi *noise floor*, RMS, VAD (*dead air*), dan fitur pitch/prosodi dasar. Skor monoton dan label filler akustik definitif ditunda sampai validasi (`VOCA-06`).
  * Pemutar rekaman berbasis `Media3 ExoPlayer` dengan *seek* presisi, kecepatan 0.75x–1.5x, dan *Audio Focus* (`VOCA-09`).
  * Konfigurasi R8/ProGuard, *resource shrinking*, **verifikasi 16 KB page size `.so`**, serta audit manifest/backup dan release signing `.aab` (`VOCA-15`, `VOCA-16`). CI dasar dibuat pada setup repositori (`VOCA-01`).

### Jalur B — On-Device STT (`sherpa-onnx`), Data Layer & Testing
* **Fokus Utama:** Lapisan penyimpanan lokal, proof-of-concept transkripsi lokal, serta penggabungan metrik evaluasi. Testing otomatis tetap menjadi tanggung jawab seluruh pemilik fitur.
* **Tanggung Jawab:**
  * Room Database (`Script`, `CueCard`, `Session`, `TimelineMarker`), DAO berbasis Flow, dan `AudioFileManager` anti-*orphan file* (`VOCA-02`).
  * Repository & ViewModel untuk CRUD proyek presentasi, target durasi, dan urutan *cue cards* (`VOCA-04`).
  * Integrasi `sherpa-onnx` (Whisper Tiny/Base INT8), mekanisme unduh/verifikasi model lokal (atau *Play Asset Delivery*), dan PoC performa (`VOCA-07`).
  * `EvaluatorEngine` (WPM dan kandidat *filler* leksikal bila PoC STT lolos, penggabungan marker DSP + STT, selisih durasi, evaluasi mandiri & catatan *timestamp*) (`VOCA-10`).
  * Menulis unit test untuk kode data/evaluator yang dimiliki; pengujian integrasi dan hardening `VOCA-13` dikerjakan lintas jalur oleh pemilik fitur terkait.

### Jalur C — Compose UI/UX, Visualisasi Waveform & Play Store Assets
* **Fokus Utama:** Pengalaman pengguna, antarmuka Material 3, visualisasi audio interaktif, dan seluruh kebutuhan administratif halaman Play Store.
* **Tanggung Jawab:**
  * Design System Material 3 (Light/Dark), `enableEdgeToEdge()` API 36, komponen *reusable*, dan Navigation Compose (`VOCA-03`).
  * Implementasi UI layar Beranda & Editor Proyek/Cue Cards (mengonsumsi ViewModel dari Jalur B) (`VOCA-04` kolaborasi UI).
  * Layar Mode Latihan: kalibrasi bila diperlukan, timer target durasi, *cue-card viewer*, dan indikator DSP (`VOCA-08`). Jangan menyebut teleprompter sebelum naskah penuh dan auto-scroll benar-benar dirancang.
  * Layar Review & Riwayat: `Canvas` *waveform* interaktif dengan marker yang jelas sumber/statusnya (termasuk kandidat yang belum tervalidasi), playback, catatan *timestamp*, pencarian/filter riwayat. Grafik tren hanya untuk metrik yang sudah stabil (`VOCA-11`).
  * Adaptive Icon (termasuk *monochrome*), AndroidX Splash Screen API, *Predictive Back*, sentralisasi `strings.xml` (`VOCA-12`).
  * Privacy Policy ID/EN pada URL publik HTTPS yang dapat diakses, Data Safety, Store Listing, dan aset grafis untuk publikasi Production (`VOCA-14`).

### Jalur Kolektif (Semua Anggota)
* Pengujian *end-to-end* build `.aab` di perangkat fisik (`VOCA-17`), testing track dan publikasi Production di Google Play (termasuk Closed Testing 12/14 bila disyaratkan jenis akun, `VOCA-18`), penyusunan laporan akhir & video demo (`VOCA-19`), serta kompilasi rilis `v1.0.0` (`VOCA-20`).
