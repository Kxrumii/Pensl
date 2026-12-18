---
title: "Daftar Issue & Spesifikasi Pekerjaan — VOCA (VOCA-01 s.d. VOCA-20)"
tags: [voca, issues, backlog, sprint]
status: needs-review
---

# Daftar Issue & Spesifikasi Pekerjaan Proyek VOCA

Kembali ke [[README|Beranda VOCA]].

**Kode Prefiks Issue:** `VOCA` (ID internal backlog, bukan nomor issue GitHub aktual)
**Target Platform:** Android (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, format rilis `.aab`)

---

## 1. Ringkasan Daftar Issue

| Kode | Judul Issue | Label | Jalur | Dependensi | Assignee |
|---|---|---|---|---|---|
| **VOCA-01** | Inisialisasi proyek Android (Compose, SDK 36, AGP minimal 8.9.1), kontrak interface, & Git workflow | `setup`, `core` | Jalur A | — | `[TBD]` |
| **VOCA-02** | Setup Room Database, entitas evaluasi/marker, & AudioFileManager privat | `data` | Jalur B | VOCA-01 | `[TBD]` |
| **VOCA-03** | Design System Material 3 (Compose), Edge-to-Edge API 36, & Navigation Compose | `ui-ux` | Jalur C | VOCA-01 | `[TBD]` |
| **VOCA-04** | Fitur CRUD proyek presentasi, target durasi, & urutan Cue Cards | `data`, `feature` | Jalur B + C | VOCA-02, VOCA-03 | `[TBD]` |
| **VOCA-05** | Engine `AudioRecord` (PCM 16 kHz -> WAV), izin mikrofon/notifikasi, & Foreground Service | `audio`, `core` | Jalur A | VOCA-01, VOCA-02 | `[TBD]` |
| **VOCA-06** | Mesin DSP Kotlin Murni (Noise Calibration, RMS, VAD, Pitch YIN, Kandidat Segmen Voiced Panjang) | `audio`, `dsp` | Jalur A | VOCA-05 | `[TBD]` |
| **VOCA-07** | PoC & Integrasi `sherpa-onnx` (Whisper Tiny/Base INT8) + Model Downloader/Asset Delivery | `ai`, `core` | Jalur B | VOCA-01, VOCA-02 | `[TBD]` |
| **VOCA-08** | Layar Mode Latihan (Kalibrasi 2 detik, Timer, Cue Card Viewer, Indikator Live DSP) | `ui-ux`, `feature` | Jalur C | VOCA-03, VOCA-04, VOCA-06 | `[TBD]` |
| **VOCA-09** | Pemutar audio `Media3 ExoPlayer` (seek presisi, 0.75x–1.5x, Audio Focus) | `audio`, `feature` | Jalur A | VOCA-05 | `[TBD]` |
| **VOCA-10** | `EvaluatorEngine` (WPM kondisional, kandidat filler leksikal, gabung marker DSP+STT, evaluasi & timestamp) | `ai`, `data` | Jalur B | VOCA-02, VOCA-06; VOCA-07 untuk STT/WPM | `[TBD]` |
| **VOCA-11** | Layar Review (Canvas Waveform Anomali + Catatan Timestamp) & Riwayat/Grafik Progres | `ui-ux`, `feature` | Jalur C | VOCA-03, VOCA-09, VOCA-10 | `[TBD]` |
| **VOCA-12** | Adaptive Icon (+Monochrome), Splash Screen API, Predictive Back, & `strings.xml` | `ui-ux`, `playstore` | Jalur C | VOCA-03 | `[TBD]` |
| **VOCA-13** | Integration/regression test, *edge cases*, dan hardening gate (ditambah unit test fitur) | `testing` | Kolektif | VOCA-04 s.d. VOCA-12 | Semua |
| **VOCA-14** | Privacy Policy (ID/EN), Data Safety, Store Listing, & Aset Grafis Play Store | `docs`, `playstore` | Jalur C | VOCA-12 | `[TBD]` |
| **VOCA-15** | Konfigurasi R8/ProGuard, shrinking resource, & verifikasi 16 KB page size `.so` | `release`, `playstore` | Jalur A | VOCA-13 | `[TBD]` |
| **VOCA-16** | Release signing (`.aab`), audit privasi manifest/backup rules, & hardening CI | `release`, `security` | Jalur A | VOCA-01, VOCA-13, VOCA-15 | `[TBD]` |
| **VOCA-17** | Pengujian end-to-end `.aab` (via `bundletool`) di perangkat fisik & *bug fixing* final | `testing`, `release` | Kolektif | VOCA-15, VOCA-16 | Semua |
| **VOCA-18** | Pengujian Play Console, Production access bila disyaratkan, & publikasi Google Play | `release`, `playstore` | Kolektif | VOCA-14, VOCA-17 | Semua |
| **VOCA-19** | Finalisasi laporan akhir UAS, slide presentasi, & video demo perangkat fisik | `docs` | Kolektif | VOCA-17 | Semua |
| **VOCA-20** | Kompilasi paket akhir UAS, Git Tag `v1.0.0`, & verifikasi bukti publikasi Google Play | `docs`, `release` | Kolektif | VOCA-14, VOCA-17, VOCA-18, VOCA-19 | Semua |

---

## 2. Rincian Pekerjaan Per Issue

### VOCA-01: Inisialisasi proyek Android (Compose, SDK 36, AGP minimal 8.9.1), kontrak interface, & Git workflow
* **Label:** `setup`, `core` | **Jalur:** A | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Membuat proyek Android Kotlin + Jetpack Compose dengan `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, dan AGP minimal **8.9.1** (gunakan versi lebih baru hanya setelah toolchain diuji).
  * Menyiapkan Version Catalog (`gradle/libs.versions.toml`) untuk Compose Material 3, Navigation Compose, Room (KSP), Media3 ExoPlayer, Coroutines, DataStore, SplashScreen, dan `sherpa-onnx`.
  * Membuat struktur paket (`core/audio`, `core/dsp`, `core/stt`, `core/data`, `domain/contract`, `ui/`) serta mendefinisikan `AudioRecorderContract` dan `SttEngineContract` + versi *Fake/Mock*.
  * Mengonfigurasi `.gitignore` (memblokir `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, `*.onnx`, `*.bin`, folder `build`).
  * Menyiapkan `main` sebagai satu-satunya branch integrasi dan melindunginya dengan Ruleset/Branch Protection (wajib PR dan required CI checks). Tidak membuat branch `develop`.
  * Menyiapkan `.github/pull_request_template.md`, label issue/PR, dan GitHub Actions minimum (`lintDebug`, `testDebugUnitTest`, `assembleDebug`).
  * Menerapkan pola satu GitHub Issue = satu branch `issue/<github-issue-number>-<short-description>` = satu PR langsung ke `main`, dengan Squash and Merge oleh project owner setelah review dan CI lolos.
* **Acceptance Criteria:** `./gradlew lintDebug testDebugUnitTest assembleDebug` lulus lokal dan CI; SDK 36 aktif tanpa error AGP; kontrak *interface* tersedia. Uji lokal harus dapat diulang oleh seluruh anggota tim.

### VOCA-02: Setup Room Database, entitas evaluasi/marker, & AudioFileManager privat
* **Label:** `data` | **Jalur:** B | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Implementasi entitas `ScriptEntity`, `CueCardEntity`, `SessionEntity`, dan `TimelineMarkerEntity`. Kolom analisis harus mendukung nilai nullable dan status pemrosesan; simpan WPM/kandidat filler hanya jika pipeline STT lulus PoC. Jangan jadikan `monotoneScore` 0–100 sebagai kolom metrik resmi pada baseline.
  * Membuat DAO reaktif berbasis Kotlin `Flow` dengan `ForeignKey.CASCADE`.
  * Membuat `AudioFileManager` terkunci di `context.filesDir/recordings/` dan `ModelStorageManager` di `context.filesDir/models/`.
  * Mengorkestrasi penghapusan baris Room dan file `.wav` secara eksplisit melalui repository/`AudioFileManager`; `ForeignKey.CASCADE` tidak menghapus file filesystem. Sediakan rekonsiliasi file yatim.
* **Acceptance Criteria:** Schema Room terkompilasi; penghapusan melalui repository membersihkan baris dan file fisik secara konsisten; tidak ada izin *storage* eksternal yang tidak diperlukan di manifest.

### VOCA-03: Design System Material 3 (Compose), Edge-to-Edge API 36, & Navigation Compose
* **Label:** `ui-ux` | **Jalur:** C | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Palet warna Material 3 (Light & Dark Mode) dengan warna semantik jelas untuk penanda anomali audio (Jeda, Filler, Monoton, Cepat, Catatan).
  * Mengaktifkan `enableEdgeToEdge()` pada `MainActivity` dan menangani `WindowInsets` (`systemBars`, `displayCutout`, `ime`) di seluruh *Scaffold*.
  * Membangun `NavHost` untuk rute: Beranda, Editor Proyek/Cue Card, Mode Latihan, Proses Analisis, Review/Playback, dan Riwayat/Statistik.
  * Komponen dasar *reusable* (area sentuh minimal `48.dp`, *empty state*, dialog konfirmasi).
* **Acceptance Criteria:** Navigasi antar-layar berjalan tanpa *crash*; tidak ada elemen UI terpotong *status bar*, *cutout*, atau *gesture bar* di Android 15/16.

### VOCA-04: Fitur CRUD proyek presentasi, target durasi, & urutan Cue Cards
* **Label:** `data`, `feature` | **Jalur:** B (ViewModel/Repo) + C (Compose UI) | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * CRUD proyek presentasi beserta input target durasi (menit & detik, validasi $> 0$).
  * Manajemen *cue cards* di dalam proyek: tambah, edit, hapus, serta ubah urutan (naik/turun atau *drag-and-drop*) yang tersimpan persisten.
  * Dialog konfirmasi sebelum menghapus proyek yang sudah memiliki sesi rekaman.
* **Acceptance Criteria:** Perubahan proyek & urutan *cue cards* persisten pasca aplikasi ditutup; input kosong ditolak dengan pesan error jelas.

### VOCA-05: Engine `AudioRecord` (PCM 16 kHz -> WAV), izin mikrofon/notifikasi, & Foreground Service
* **Label:** `audio`, `core` | **Jalur:** A | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Alur *runtime permission* `RECORD_AUDIO` lengkap dengan dialog *rationale* dan pintasan ke Pengaturan jika ditolak permanen. `POST_NOTIFICATIONS` diminta secara kontekstual bila aplikasi ingin notifikasi FGS tampil pada notification drawer; penolakan izin ini tidak boleh otomatis menggagalkan perekaman/FGS.
  * Deklarasi `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MICROPHONE` dengan `android:foregroundServiceType="microphone"`.
  * Membangun `AudioRecordingService` dengan notifikasi persisten selama sesi berlangsung.
  * Implementasi `AudioRecord` (16 kHz, Mono, PCM 16-bit) + `WavFileWriter` yang mendukung *state* `IDLE`, `CALIBRATING`, `RECORDING`, `PAUSED`, `STOPPED` dan menghitung durasi dari jumlah *frame* PCM (anti *time-drift*).
* **Acceptance Criteria:** Menghasilkan file `.wav` valid; tetap merekam stabil saat layar terkunci/*minimized*; notifikasi FGS dihentikan saat sesi selesai. Jika `RECORD_AUDIO` ditolak, jangan mulai service dan tampilkan penjelasan; jika hanya `POST_NOTIFICATIONS` ditolak, perekaman tetap dapat dimulai bila syarat FGS lain terpenuhi.

### VOCA-06: Mesin DSP Kotlin Murni (Noise Calibration, RMS, VAD, Pitch YIN, Kandidat Segmen Voiced Panjang)
> Catatan: hasil akustik berupa kandidat segmen voiced panjang, bukan label filler final. Uji precision/recall berlabel sebelum ditampilkan sebagai metrik pengguna.
* **Label:** `audio`, `dsp` | **Jalur:** A | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Kalibrasi *noise floor* 2 detik awal untuk ambang VAD adaptif.
  * Kalkulasi RMS per *frame* untuk *live waveform* UI, `waveformPeaksJson`, dan deteksi suara terlalu pelan.
  * Deteksi kandidat `LONG_PAUSE` ($> 1,5$ detik) dan akumulasi `activeSpeakingDurationMs`.
  * Estimasi *pitch* fundamental via YIN/Autokorelasi ringan dan simpan fitur prosodi dasar. Jangan menghasilkan `monotoneScore` 0–100 sebelum formula dan validasinya disetujui.
  * Tandai kandidat segmen voiced panjang (`FILLER_ACOUSTIC_CANDIDATE`) untuk evaluasi; jangan menghitungnya sebagai filler definitif.
* **Acceptance Criteria:** Modul DSP tidak memblokir perekaman; VAD dan marker jeda diuji terhadap anotasi manual dengan toleransi yang ditetapkan. Kandidat voiced panjang tidak boleh dipromosikan sebagai filler final hanya dari aturan heuristik.

### VOCA-07: PoC & Integrasi `sherpa-onnx` (Whisper Tiny/Base INT8) + Model Downloader/Asset Delivery
* **Label:** `ai`, `core` | **Jalur:** B | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * **Target Minggu ke-2 (Kill Switch):** Uji satu rilis `sherpa-onnx` yang dipin versinya, AAR/ABI yang dipakai, dan model Whisper multilingual yang dipilih. Catat checksum, lisensi, ukuran unduhan, memory peak, waktu inferensi, kualitas transkrip, serta verifikasi 16 KB pada seluruh `.so` dari artefak akhir.
  * Menguji transkripsi file `.wav` Bahasa Indonesia berdurasi 60 detik di ponsel terlemah milik tim.
  * Membangun mekanisme ketersediaan model (pilihan tim: *in-app downloader* dengan *progress bar*, resume/retry, & verifikasi SHA-256 **atau** Google Play Asset Delivery).
* **Acceptance Criteria:** Catat waktu inferensi, RTF, peak memory, WER/CER dan filler recall pada sampel berlabel; tidak OOM/crash pada perangkat minimum. Setelah model terpasang, proses inferensi berjalan lokal tanpa mengirim audio ke jaringan. Target <15 detik untuk audio 60 detik adalah sasaran PoC, bukan jaminan sebelum benchmark.

### VOCA-08: Layar Mode Latihan (Kalibrasi 2 detik, Timer, Cue Card Viewer, Indikator Live DSP)
* **Label:** `ui-ux`, `feature` | **Jalur:** C | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Animasi singkat tahap kalibrasi ruangan 2 detik (*"Mohon tenang sejenak..."*).
  * Timer target berjalan sinkron dengan `activeSessionDurationMs`; tampilkan indikator warna (normal, mendekati 85–90% target, *overtime*). Timeline playback memakai `recordedAudioDurationMs`.
  * *Cue card viewer* yang bisa digeser (*HorizontalPager* / tombol Sebelumnya–Berikutnya) tanpa memutus rekaman.
  * Visualisasi amplitudo langsung + lencana peringatan halus (*"Suara pelan"*, *"Jeda panjang"*).
  * `FLAG_KEEP_SCREEN_ON` khusus saat sesi aktif + dialog konfirmasi jika tombol kembali ditekan.
* **Acceptance Criteria:** Pengalaman latihan responsif tanpa *dropped frames*; menekan Selesai langsung memicu transisi ke layar analisis pasca-rekam.

### VOCA-09: Pemutar audio `Media3 ExoPlayer` (seek presisi, 0.75x–1.5x, Audio Focus)
* **Label:** `audio`, `feature` | **Jalur:** A | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Implementasi `AudioPlayerController` memakai AndroidX `Media3 ExoPlayer`.
  * Fitur Play, Pause, Stop, *seek* presisi ke `timestampMs`, lompat -5 dtk / +5 dtk, dan kontrol kecepatan (0.75x, 1.0x, 1.25x, 1.5x).
  * Manajemen *Audio Focus* otomatis (pause saat panggilan masuk/audio lain) dan pembersihan *resource* (`release()`) sesuai *lifecycle*.
* **Acceptance Criteria:** Seek ke marker akurat tanpa *lag*; perubahan kecepatan tidak memutus audio; nol *memory leak* saat keluar layar.

### VOCA-10: `EvaluatorEngine` (WPM, Filler Leksikal ID, gabung marker DSP+STT, evaluasi & timestamp)
* **Label:** `ai`, `data` | **Jalur:** B | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Menghitung WPM sesi dan articulation rate dengan definisi durasi yang telah disepakati, mendeteksi kandidat *filler* leksikal Bahasa Indonesia dari hasil STT, dan menghitung selisih durasi aktual vs target.
  * Bila STT lulus PoC, gabungkan marker DSP (`LONG_PAUSE`, kandidat akustik/prosodi) dengan kandidat STT (`FILLER_LEXICAL_CANDIDATE`, laju cepat/lambat) lalu simpan ke Room. Bila STT tidak lulus, evaluator tetap menghasilkan insight DSP yang tervalidasi tanpa WPM/filler leksikal. Jangan menganggap timestamp kata tersedia sebelum granularitas output STT/alignment dibuktikan.
  * Menyediakan fungsi ViewModel untuk menyimpan skor evaluasi mandiri (1–5), catatan umum, serta tambah/hapus catatan `USER_NOTE` pada detik tertentu.
* **Acceptance Criteria:** Hasil analisis tersimpan konsisten ke Room; seluruh perhitungan metrik akurat dan deterministik.

### VOCA-11: Layar Review (Canvas Waveform Anomali + Catatan Timestamp) & Riwayat/Grafik Progres
* **Label:** `ui-ux`, `feature` | **Jalur:** C | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Kartu ringkasan menampilkan metrik yang benar-benar tersedia dan tervalidasi: durasi, rasio/jumlah jeda bila VAD lulus uji, level rekaman relatif, catatan mandiri, serta WPM hanya bila STT dan definisi durasi lulus gate. Kandidat filler/prosodi harus diberi label kandidat; jangan tampilkan total filler definitif atau skor monoton 0–100 pada baseline.
  * Komponen Jetpack Compose `Canvas` untuk merender `waveformPeaksJson` dengan titik/sorotan warna anomali; mengetuk titik anomali atau item daftar catatan langsung memindahkan `ExoPlayer` ke detik tersebut.
  * Tab/Bagian Transkrip (hanya jika STT lulus PoC) dengan sorotan kandidat filler yang dapat ditinjau pengguna, form refleksi mandiri, dan tombol *"Tandai Detik Ini"*.
  * Layar Riwayat: daftar sesi terbaru, pencarian judul/catatan dan transkrip bila tersedia, filter proyek/status, serta grafik tren hanya untuk metrik yang tervalidasi dan konsisten antar-versi analisis.
* **Acceptance Criteria:** Mengetuk marker di *waveform* atau daftar langsung melompatkan posisi audio; pencarian dan filter berjalan instan.

### VOCA-12: Adaptive Icon (+Monochrome), Splash Screen API, Predictive Back, & `strings.xml`
* **Label:** `ui-ux`, `playstore` | **Jalur:** C | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Adaptive Icon VOCA (`foreground`, `background`, `monochrome` untuk Themed Icons Android 13+) dengan *safe zone* presisi.
  * AndroidX Core SplashScreen API tanpa layar putih kosong.
  * Verifikasi `android:enableOnBackInvokedCallback="true"` dan `BackHandler` Compose untuk *Predictive Back* Android 14/15/16.
  * Seluruh teks UI terpusat di `res/values/strings.xml` (tidak ada teks *hardcoded*).
* **Acceptance Criteria:** Ikon proporsional di semua bentuk *launcher*; gestur kembali mulus di Android 15/16.

### VOCA-13: Integration/regression test, *edge cases*, dan hardening gate
* **Label:** `testing` | **Jalur:** Kolektif (dengan pemilik fitur) | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Menulis integration/regression test untuk alur rekam–pause–resume–stop–review, DSP (RMS/VAD/marker jeda) pada sinyal sintetis/berlabel, definisi durasi, WPM dan parser kandidat filler hanya jika STT lulus PoC, repository/file cleanup, dan Room DAO *in-memory*. Unit test dasar tetap dibuat bersama setiap fitur, bukan ditunda ke issue ini.
  * Menangani *edge cases*: file `.wav` hilang/korup, rekaman $< 1$ detik, ruang penyimpanan penuh, koneksi putus saat mengunduh model STT, rotasi layar saat merekam/memutar, izin dicabut dari Pengaturan, backup/restore data lokal, dan rekonsiliasi file yatim.
* **Acceptance Criteria:** `./gradlew testDebugUnitTest` 100% hijau; seluruh *edge case* tampil dengan pesan aman tanpa *force close*.

### VOCA-14: Privacy Policy (ID/EN), Data Safety, Store Listing, & Aset Grafis Play Store
* **Label:** `docs`, `playstore` | **Jalur:** C | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Menyusun `docs/PRIVACY_POLICY.md` (ID & EN) dan mempublikasikannya ke URL publik yang aktif. Pernyataan pemrosesan lokal, transmisi data, analytics/crash reporting, downloader, backup, dan SDK harus mengikuti audit implementasi final; jangan membuat klaim “tidak mengumpulkan data” atau “internet hanya untuk model” sebelum aliran data dibuktikan.
  * Menyusun `docs/PLAYSTORE_LISTING.md`: Judul maks 30 karakter, *Short Description* (80 kar), *Full Description* (4.000 kar), jawaban kuesioner *Data Safety*, *Content Rating* (IARC), dan rencana rekrut tester bila jalur closed testing diwajibkan. Minimum 12 tester selama 14 hari hanya berlaku untuk akun personal dalam kategori/tanggal yang ditetapkan Google Play.
  * Menyiapkan aset grafis di `docs/store-assets/`: Icon 512×512 px, Feature Graphic 1024×500 px, 4–6 screenshot asli 9:16.
* **Acceptance Criteria:** URL Privacy Policy aktif tanpa login; seluruh dimensi aset dan deklarasi Data Safety 100% selaras dengan perilaku aplikasi.

### VOCA-15: Konfigurasi R8/ProGuard, shrinking resource, & verifikasi 16 KB page size `.so`
* **Label:** `release`, `playstore` | **Jalur:** A | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Mengaktifkan `isMinifyEnabled = true` dan `isShrinkResources = true` pada `release`.
  * Menyusun aturan `proguard-rules.pro` agar Room, Media3, dan kelas JNI `sherpa-onnx` tidak rusak akibat *obfuscation* R8.
  * Menghasilkan `mapping.txt` dan menonaktifkan log debug (`Log.d`/`Log.v`) pada build rilis.
  * Memeriksa seluruh file `.so` di dalam `.aab` melalui **APK Analyzer** untuk memastikan **100% kompatibel dengan 16 KB ELF page size**.
* **Acceptance Criteria:** `./gradlew bundleRelease` sukses; aplikasi *release* (ter-obfuscate) menjalankan perekaman tanpa regresi; bila STT termasuk build, jalur JNI juga lolos tanpa `UnsatisfiedLinkError` atau `ClassNotFoundException`; lulus audit 16 KB page size.

### VOCA-16: Release signing (`.aab`), audit privasi manifest/backup rules, & hardening CI
* **Label:** `release`, `security` | **Jalur:** A | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Membuat *upload keystore* (`.jks`) lokal dan membaca kredensial melalui `keystore.properties` (di luar Git).
  * Memperluas CI yang sudah dibuat pada `VOCA-01` untuk pemeriksaan build release, artefak, secret handling, dan gate branch. Jangan menyimpan upload keystore/kredensial di Git.
  * Mengaudit *Merged Manifest* dan menetapkan aturan backup untuk seluruh data pengguna—termasuk Room/transkrip/catatan, rekaman, serta model—sesuai keputusan cloud backup vs device-to-device transfer. Jangan hanya mengecualikan folder `recordings/` dan `models/` bila klaim privasi mengharuskan seluruh data latihan tetap lokal.
* **Acceptance Criteria:** Nol kredensial di riwayat Git; CI dasar dan release gate hijau; keputusan backup terdokumentasi dan aturan Android 11 ke bawah serta Android 12+ diuji; *Merged Manifest* sesuai kebijakan.

### VOCA-17: Pengujian end-to-end `.aab` (via `bundletool`) di perangkat fisik & *bug fixing* final
* **Label:** `testing`, `release` | **Jalur:** Kolektif | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Ekstrak APK dari `app-release.aab` via `bundletool` dan pasang di minimal 2–3 perangkat Android fisik berbeda (berbeda merek/versi OS).
  * Jalankan skenario lengkap dari pembuatan proyek hingga hapus sesi; alur unduh model diuji bila STT masuk build, catat di tabel UAT (*Black-box testing*), dan perbaiki seluruh *bug* kritis/mayor.
* **Acceptance Criteria:** 100% skenario UAT berstatus *Pass*; nol *crash* pada perangkat fisik.

### VOCA-18: Pengujian Play Console, Production access bila disyaratkan, & publikasi Google Play
* **Label:** `release`, `playstore` | **Jalur:** Kolektif | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Mengunggah build ke **Internal Testing** untuk verifikasi distribusi awal; gunakan **Closed Testing** bila diwajibkan akun atau dipilih sebagai tahap QA tambahan. Unggah `mapping.txt` yang cocok dengan build ketika diperlukan untuk diagnosis crash.
  * Memeriksa jenis dan tanggal pembuatan akun developer. Jika termasuk akun personal baru yang terkena persyaratan Google Play, penuhi closed testing sedikitnya 12 tester yang tetap *opted-in* secara kontinu selama 14 hari sebelum mengajukan akses Production. Jika tidak terkena syarat tersebut, gunakan testing track yang sesuai dan jangan mengklaim syarat 12/14 sebagai kewajiban akun.
  * Memantau hasil testing, crash/ANR, kompatibilitas perangkat, dan umpan balik. Selesaikan temuan blocker sebelum mengajukan publikasi Production.
  * Mengajukan build ke Production, menyelesaikan review Play Console, memulai rollout yang disetujui, dan memverifikasi listing aplikasi benar-benar tersedia di Google Play pada negara/track sasaran.
  * Memantau *Android Vitals* / *Crash reports* dan mengumpulkan umpan balik penguji. Jika ditemukan blocker, perbaiki dan unggah build baru sebelum melanjutkan ke Production; jangan mewajibkan pembaruan tambahan jika tidak ada temuan yang memerlukannya.
* **Acceptance Criteria:** Jalur testing yang diwajibkan akun telah dipenuhi; jika aturan 12/14 berlaku, bukti 12 tester *opted-in* kontinu selama 14 hari tersedia; build Production lolos pemeriksaan/review Google Play dan aplikasi berhasil dipublikasikan pada track Production. AAB yang baru diunggah ke testing track belum memenuhi issue ini.

### VOCA-19: Finalisasi laporan akhir UAS, slide presentasi, & video demo perangkat fisik
* **Label:** `docs` | **Jalur:** Kolektif | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Menyusun laporan akhir UAS (Latar Belakang, Arsitektur Dual-Phase DSP+STT, Skema DB, Standar Play Store, Bukti Teknis SDK 36/CI/R8/16 KB/UAT, dan matriks kontribusi anggota tim).
  * Menyusun *slide* presentasi dan merekam video demo langsung dari perangkat fisik (memperlihatkan proses latihan, perekaman, dan review DSP; transkrip hanya ditampilkan bila STT lolos PoC).
* **Acceptance Criteria:** Laporan `.pdf`/`.docx`, *slide*, dan video demo jernih siap dikumpulkan.

### VOCA-20: Kompilasi paket akhir UAS, Git Tag `v1.0.0`, & verifikasi bukti publikasi Google Play
* **Label:** `docs`, `release` | **Jalur:** Kolektif | **Branch:** `issue/<github-issue-number>-<short-description>`
* **Hal yang Harus Dibereskan:**
  * Pastikan seluruh issue yang menjadi dependensi sudah masuk ke `main` melalui PR masing-masing dan Squash and Merge oleh project owner; tidak ada merge dari `develop`.
  * Buat Git Tag `v1.0.0` pada commit `main` yang menjadi sumber build aplikasi Production yang dipublikasikan, lalu buat GitHub Release.
  * Verifikasi seluruh artefak: link GitHub, AAB final, `mapping.txt`, URL Privacy Policy, bukti listing/halaman aplikasi Production di Google Play, laporan, *slide*, video demo, dan checklist rilis.
* **Acceptance Criteria:** Tag `v1.0.0` menunjuk commit yang sesuai dengan build Production; aplikasi tersedia di Google Play; seluruh berkas pengumpulan akhir terverifikasi.


## 3. Catatan tata kelola backlog

- Issue internal `VOCA-01` tidak otomatis berarti GitHub Issue #1. Simpan pemetaan `VOCA-ID ↔ GitHub issue URL/number` pada project tracker.
- Unit test harus dibuat bersama implementasi masing-masing issue. `VOCA-13` menjadi integration/regression, edge-case, dan hardening gate, bukan tempat menunda seluruh testing sampai akhir.
- CI minimum (`lint`, `test`, `assembleDebug`) dibuat sejak fondasi `VOCA-01`; `VOCA-16` mengerjakan release signing, audit manifest/backup, dan hardening CI.
- Verifikasi 16 KB untuk dependency native dimulai pada PoC `VOCA-07`, bukan menunggu `VOCA-15`.
- `EvaluatorEngine` tidak memiliki ketergantungan logis pada playback `VOCA-09`. Playback dibutuhkan oleh layar Review dan catatan timestamp; evaluasi murni dapat dikembangkan dan diuji tanpa ExoPlayer.
- Pemetaan Jalur A/B/C adalah usulan kapasitas, bukan assignee final. Konfirmasi beban kerja dan skill tiap anggota sebelum sprint.
