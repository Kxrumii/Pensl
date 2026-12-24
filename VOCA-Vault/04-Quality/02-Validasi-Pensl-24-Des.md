---
title: Validasi Pensl V2 pada 24 Desember 2026
updated: 2026-12-24
tags: [pensl, testing, v2]
---

# Validasi Pensl V2 pada 24 Desember 2026

Pelaksanaan [[03-Execution/17-Audit-dan-Rencana-Validasi-Pensl]] pada basis 928c974 dengan perubahan lokal untuk pengujian. ID preview app.project.kel2.v2test. Kode aplikasi release dan DSP tidak berubah.

## Verifikasi lokal

| Pemeriksaan | Bukti |
|---|---|
| JVM | XML mencatat app 337, engine 66, DSP 69, total 472 tanpa skip atau gagal. Gradle menggunakan hasil yang sudah mutakhir untuk sebagian tugas. |
| Emulator | Pixel_10a Android 17, XML mencatat 23 kasus, 22 lulus dan 1 dilewati karena durasi khusus HP. Tujuh tes migrasi termasuk dalam hasil ini. |
| Release | APK dan AAR dibangun lokal. Manifest dan pemeriksaan sherpa lulus. Alignment 16 KB lulus untuk 8 pustaka AAR dan 22 pustaka APK. Lint debug 0 error, 29 peringatan. |
| CI | Pemeriksaan XML lokal mewajibkan lima skenario. Workflow GitHub memakai emulator API 35 dan belum dijalankan di GitHub. |

### Perjalanan pengguna

- EntryJourneyTest menguji contoh dari Library kosong ke Canvas Shimmer dan ACTION_SEND berisi sampel ke Ringkas, termasuk rekreasi Activity. Gunakan freshLibrary=true hanya di emulator sementara yang kosong. EditorJourneyTest menguji Daftar, Canvas, A/B, riwayat dan batal preview.
- SimpleLayoutTest menguji 8 ukuran ruang kerja × 2 bahasa × 2 tema × 2 skala font. Ukuran dalam dp adalah 360×660, 720×260, 559×320, 560×320, 639×479, 640×480, 800×1200 dan 1200×800. Putar terlihat dan aktif. Hasil, judul NR, buka Canvas dan ekspor bisa dijangkau. Cakupan terbatas pada isi Ringkas. Toolbar, insets, TalkBack dan penilaian keterbacaan visual perlu pemeriksaan tersendiri.
- FrozenExportTest memakai Saver dari PendingExport, penyimpanan project, planner, render offline, encoder dan decoder WAV. Setelah dokumen diubah ke Asli, hasil pemulihan Pendar cocok dengan sampel referensi hingga toleransi 0,000001. Kontrol negatif Asli lebih pendek.
- Secara terpisah, buka After Rain lewat contoh, ekspor, tolak notifikasi, lalu hentikan proses preview dengan am kill ketika DocumentsUI menunggu. Pastikan PID hilang sebelum Save dan berubah setelah Save. Ulangi untuk WAV. Hasil M4A AAC 23,915 detik dan WAV 16-bit 23,856 detik, keduanya stereo 48 kHz, bisa didekode penuh oleh FFmpeg. Skenario ini belum mengubah revisi saat proses mati.
- Tes host ExportCoordinatorTest mencakup pembatalan, ruang habis dan kegagalan akses tujuan. Simulasi penyedia dokumen Android yang gagal pada perangkat masih terbuka.

### Cara mengulang

Gunakan satu emulator sementara kosong untuk perintah connected. Hindari menjalankannya pada HP yang sedang mengukur audio.

```sh
ANDROID_SERIAL=emulator-5582 ./gradlew --offline -PisolatedTest -Pandroid.testInstrumentationRunnerArguments.freshLibrary=true :app:connectedDebugAndroidTest
python3 scripts/check_android_journeys.py app/build/outputs/androidTest-results/connected
./gradlew --offline -PisolatedTest :app:testDebugUnitTest :engine:testDebugUnitTest :dsp:test :app:lintDebug :app:assembleRelease :engine:assembleRelease
```

## Pengukuran perangkat fisik

Infinix X6871, Android 16, preview debug, sampel bawaan dibuat loop, gain pengujian −60 dB setelah rangkaian. Perangkat terhubung daya. Saat diperiksa di tengah tes baterai 23% dan suhu baterai 36,3 °C. Rute keluaran belum dikonfirmasi. Ketujuh preset lolos uji singkat 6 detik per preset.

### Uji 600 detik per preset

Satu putaran berjalan pada paket uji yang memeriksa kemajuan callback dan perubahan penghitung per interval, tetapi masih menggagalkan preset ketika rata-rata kumulatif melewati 70% pada salah satu titik pengamatan. Angka callback di bawah berasal dari pembacaan kumulatif terakhir, termasuk pemanasan satu detik. Kolom xrun dan underrun adalah pertambahan sesudah detik pertama.

| Preset | Callback | Xrun | Underrun (frame) | Putusan runner saat uji |
|---|---:|---:|---:|---|
| Asli | 0,83% | 2 | 0 | Gagal |
| Natural | 16,72% | 1 | 0 | Gagal |
| Podcast | 18,56% | 0 | 0 | Lulus |
| Voiceover | 18,40% | 1 | 0 | Gagal |
| Pendar | 69,87% | 0 | 0 | Gagal karena pemeriksaan sementara |
| Ruang | 27,33% | 3 | 0 | Gagal |
| Lo-Fi | 7,36% | 1 | 0 | Gagal |

**Tahan kandidat rilis.** Total delapan xrun pada lima preset. Asli dan Natural bertambah pada interval 121–181 detik, Voiceover 241–301 detik, Ruang dan Lo-Fi 61–121 detik. Mesin menaikkan buffer setelah gangguan. Pada Asli, rata-rata hanya 0,83% sehingga data ini belum cukup untuk mengaitkan seluruh gangguan dengan biaya efek.

**Koreksi pengukuran.** D-084 di [[06-Project-Management/02-Decision-Log]] menetapkan rata-rata callback. Pendar memiliki beberapa interval di atas ambang, tetapi rata-rata kumulatif akhir 69,87%. Bila waktu satu detik pertama dikeluarkan dengan selisih total mikrodetik dibagi selisih jumlah callback, hasilnya 69,88%. Tidak ada tambahan xrun atau underrun pada Pendar. Runner baru memisahkan peringatan interval dari syarat rata-rata setelah pemanasan. Macet, reset, perubahan format, pembukaan ulang stream, xrun dan underrun tetap menggagalkan pengukuran. Hasil runner lama dipertahankan di tabel. Uji 600 detik belum diulang dengan runner akhir.

## Keputusan lanjutan

1. Uji terkontrol dengan buffer awal dua, tiga, lalu empat burst pada perangkat dan rute yang sama. Ukur tambahan latensi, xrun, kondisi daya dan suhu. Dahulukan Asli untuk memisahkan beban efek dari gangguan stream, lalu Ruang dan Pendar. Pertahankan dua burst sebagai bawaan sampai ada perbandingan.
2. Ulangi D-084 pada kandidat terpilih. Pisahkan pengukuran loop statis dari pan, zoom, perubahan graf, perpindahan rute dan kehilangan fokus.
3. Lanjutkan pengujian UI editor penuh, tablet fisik, aksesibilitas, serta kegagalan storage. Uji dengar setara loudness dan UAT pemilik tetap menjelang rilis. Belum ada perubahan karakter Pendar atau publikasi.

### Verifikasi runner akhir

Pasang APK preview dan APK tes dari build yang sama. Percobaan awal dengan APK preview lama menghasilkan NoSuchMethodError pada intervalMicros. Setelah keduanya sinkron, tujuh preset lulus 6 detik per preset, Pendar 69,00%. Hasil singkat ini hanya memverifikasi jalur pengukuran. Delapan xrun dalam pengukuran panjang tetap terbuka.
