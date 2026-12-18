---
title: "Sesi, rekaman dan Record Studio"
type: product-design
status: needs-review
updated: 2026-12-18
tags: [voca, redesign, session, recording]
---

# Sesi, rekaman dan Record Studio

[[01-Product/03-Redesign-Ruang-Latihan|Peta redesign]] · [[06-Project-Management/02-Decision-Log|Decision Log]]

## Tiga kontrol yang terpisah

**D-027.** Setiap tool bisa digunakan langsung. Session Controller dapat mengendalikan kelompok alat yang dipilih. Alat yang sepenuhnya mandiri memerlukan banyak ketukan untuk memulai latihan. Jika semua harus mengikuti sesi, pengguna kehilangan cara cepat untuk sekadar membaca atau merekam.

| Sistem | Fungsi | Contoh |
|---|---|---|
| Practice Mode | Menyederhanakan tampilan dan mengunci susunan | Membaca naskah layar penuh tanpa memulai sesi |
| Practice Session | Mengukur latihan dan memberi perintah ke alat yang ikut sesi | Presentasi 10 menit tanpa merekam |
| Recording | Mengambil audio dari mikrofon | Quick Record tanpa project atau rekam beberapa bagian selama latihan |

Pengguna dapat merekam dari canvas biasa, ketika layout terkunci maupun dalam Practice Mode. Berpindah halaman tidak menghentikan sesi atau membuat take baru.

### Usulan kontrol sesi

| Aksi | Perilaku |
|---|---|
| Start | Mulai waktu latihan dan jalankan alat yang mengikuti Start |
| Pause | Jeda waktu aktif dan alat yang mengikuti Pause |
| Resume | Lanjutkan alat yang dijeda oleh sesi, pertahankan alat yang dijeda manual |
| Restart | Ulangi latihan. Lindungi take aktif dan minta konfirmasi sebelum mengulang |
| Finish | Tutup sesi, simpan hasil dan selesaikan take yang mengikuti sesi |

Contoh pengaturan per alat mencakup mulai bersama sesi, ikut jeda, berhenti bersama sesi dan reset setelah selesai. Timer bisa langsung berjalan, teleprompter mulai tiga detik kemudian, PDF mempertahankan slide, sedangkan audio menunggu pengguna menekan Play. Meter mengikuti sumber mikrofon.

Usulan privasi adalah mematikan rekam otomatis secara default. Pengguna perlu memilihnya secara eksplisit dan memberi izin mikrofon. Selama merekam, tampilkan status serta akses untuk menjeda, melanjutkan, menandai dan menghentikan rekaman. Jika mikrofon ditolak, latihan tanpa rekaman tetap dapat dipakai.

### Cara membaca durasi

Contoh latihan terdiri dari 2 menit tanpa rekam, 5 menit merekam, 1 menit Pause sesi dan 3 menit melanjutkan rekaman. Jika perekam mengikuti Pause, hasil yang diharapkan adalah 11 menit durasi keseluruhan, 10 menit latihan aktif, 1 menit jeda manual dan 8 menit audio. Diam alami saat mikrofon merekam tetap masuk file. Durasi bicara hasil analisis merupakan metrik tersendiri. Laju bicara tidak dihitung pada v1 (D-002 SUPERSEDED).

## Riwayat dan beberapa take

**D-028.** Riwayat yang hanya menyimpan rekaman menghilangkan latihan tanpa mikrofon. Riwayat per sesi saja menyulitkan perbandingan latihan berulang untuk materi yang sama. Kita memilih **Project → Session → Take** dengan History global dan akses ke Quick Recordings.

- **Project** mengelompokkan materi, halaman, konfigurasi dan riwayat.
- **Session** adalah satu pelaksanaan latihan. Simpan juga sesi tanpa rekaman. Penggunaan stopwatch secara mandiri tidak perlu otomatis membuat sesi.
- **Take** adalah satu pengambilan audio. Pause lalu Resume melanjutkan take yang sama. Stop menyelesaikan take. Start Record berikutnya membuat take baru dalam sesi tersebut.
- **History global** menampilkan sesi dan rekaman lintas project tanpa menggandakan file. Quick Record tanpa project tetap dapat ditemukan di Recording Library. Aturan untuk rekaman dari canvas tanpa sesi masih perlu dirinci.

Usulan data sesi meliputi tanggal, durasi, jeda, target saat latihan, alat yang digunakan dan catatan evaluasi. Take menyimpan identitas, nama, waktu, durasi, audio asli, hasil pemrosesan opsional, waveform, marker dan hasil analisis yang tersedia.

**Contoh.** Sesi pertama Presentasi UAS berdurasi 12 menit 30 detik dengan dua take berdurasi 5 menit 20 detik dan 6 menit 10 detik. Sesi kedua berlangsung 10 menit 15 detik tanpa rekaman. Keduanya tetap bisa dibandingkan dari project yang sama.

## Keputusan Record Studio

**D-030 · Disepakati 17 Desember 2026.** Pertahankan halaman Record Studio terpisah untuk v1. Pengguna dapat merekam langsung dari canvas, lalu memilih take untuk dibuka di Studio. Pertahankan jalur rekam cepat dan manfaatkan kembali fondasi mikrofon yang sama. Dalam jangka panjang, Studio menjadi workspace khusus dengan susunan bawaan yang dapat dikustomisasi. Sebagian alatnya bisa digunakan di canvas latihan.

| Opsi yang dibahas | Manfaat | Konsekuensi |
|---|---|---|
| A. Dedicated Record Studio, dipilih untuk v1 | Mempertahankan alur rekam dan pemrosesan yang sudah dikenal | Perlu transisi yang jelas dari hasil latihan ke Studio |
| B. Fully Modular Studio | Waveform, EQ, compressor, denoiser, A/B dan ekspor dapat disusun bebas | Kompleks untuk pemula dan memerlukan pemisahan seluruh UI Studio sekaligus |
| C. Workspace khusus, dipilih untuk jangka panjang | Pengguna bisa langsung memakai susunan Studio atau mengaturnya sendiri | Memerlukan fondasi layout dan tool yang sudah matang |

Alternatif awal recorder sebagai widget bebas berisiko membuat kontrol Stop tertutup atau membuat beberapa pengendali mikrofon. Usulan v1 menempatkan kontrol rekam pada toolbar sesi. Waveform, level meter, durasi dan peringatan clipping dapat menjadi tampilan opsional. Merekam mikrofon saja merupakan titik awal. Mixing backing track, audio video, multitrack serta sinkronisasi lintas perangkat audio memerlukan validasi latency dan kebocoran suara speaker.

## Temuan dari kode yang sudah ada

Pemeriksaan statis pada `main` per 18 Desember 2026, di bawah `app/src/main/java/id/voca/audio/`. Belum ada pengujian di perangkat fisik untuk alur redesign.

| Lokasi | Temuan dan dampak |
|---|---|
| `di/AppContainer.kt`, `core/audio/RecordingSessionController.kt` | Latihan dan Studio sudah berbagi controller dengan start, pause, resume, stop dan cancel |
| `core/audio/AudioCaptureEngine.kt`, `MicrophoneRecordingService.kt` | AudioRecord menulis WAV PCM 16-bit mono 48 kHz. Saat dijeda, sampel dilewati |
| `ui/practice/PracticeSessionScreen.kt` | Ada timer, naskah, marker dan waveform. Timer saat rekam masih mengikuti waktu audio |
| `ui/record/RecordStudioSessionScreen.kt`, `ui/review/PracticeReviewScreen.kt` | Hasil latihan dapat dibuka di Studio. Logika penyimpanan masih tersebar di UI |
| `core/audio/StudioProcessingPipeline.kt`, `SyncedAbAudioPlayer.kt`, `AudioExporter.kt` | Ada DSP, Noise Reduction, perbandingan asli/hasil serta ekspor WAV dan M4A. Pipeline memuat WAV ke memori sekaligus (risiko pada rekaman panjang, issue #8) |
| `core/data/repository/RecordingSessionRepository.kt`, `di/AppContainer.kt` | `cleanupOrphanRecordingFiles` dijalankan saat inisialisasi dan menghapus WAV yang tidak ada di database. Rekaman yang terputus sebelum tercatat bisa hilang (issue #7) |
| `core/data/local/VocaEntities.kt` | Satu sesi menunjuk satu file mentah dan satu file Studio. Model beberapa take belum ada (issue #1) |

Tes unit yang ada mencakup repository, preset bawaan, katalog dan manajer model Noise Reduction, serta `:dsp`. Tidak ada tes instrumentasi yang membuktikan perekaman fisik, persistensi beberapa take atau keamanan perpindahan layar. Lihat [[03-Execution/05-Rilis-Bertahap-dan-Validasi|skenario uji]].
