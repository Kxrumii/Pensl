# Draf Jawaban Play Console — Pensl 2.0.0 (sebelumnya VOCA)

Draf isian Data Safety, App Content, dan deklarasi foreground service untuk **Pensl** (`app.project.kel2`, `versionCode = 2`, `versionName = 2.0.0`). Disusun dari `app/src/main/AndroidManifest.xml`, `ExportService.kt`, dan audit merged manifest lewat `scripts/check_manifest.sh`.

## Urutan pengisian di Play Console

1. **Store settings:** kategori aplikasi (**Musik & Audio**) dan **email kontak developer** (dirujuk privacy policy sebagai kontak).
2. **App content:** kebijakan privasi, iklan, akses aplikasi, content rating, target audiens, aplikasi berita, Data safety, dan deklarasi foreground service.
3. **Store listing:** teks dari [listing-id.md](store-assets/listing-id.md) dan [listing-en.md](store-assets/listing-en.md), ikon 512×512 (`icon-512.png`), feature graphic 1024×500 (`feature-graphic.png`), dan 5 screenshot HP terbaru.

Isian dilakukan oleh pemilik akun Play Console. Pernyataan di formulir ini atas nama pengembang.

## Data Safety

| Pertanyaan | Jawaban | Dasar |
|---|---|---|
| Apakah aplikasi mengumpulkan atau membagikan data pengguna yang diperlukan? | Tidak | Rekaman audio, berkas impor, proyek graf efek, preset pengguna, dan cache sementara hanya disimpan serta diproses di penyimpanan privat perangkat. Dependensi runtime hanya AndroidX, Compose, Room, Media3, `:dsp`, `:engine` C++17 (Oboe, Signalsmith, LAME), serta `sherpa-onnx`/`onnxruntime` lokal — tanpa Firebase, Play Services, SDK iklan, atau analitik. |
| Apakah semua data pengguna dienkripsi saat transit? | Tidak berlaku | Tidak ada data pengguna yang dikirim ke server. Unduhan model Noise Reduction opsional memakai HTTPS. |
| Apakah pengguna bisa meminta data dihapus? | Tidak berlaku | Tidak ada akun dan tidak ada data di server. Data lokal, cache, serta model dapat dihapus dari dalam aplikasi atau lewat *Clear Storage* di Pengaturan Android. |

Catatan: GitHub Releases yang menghosting unduhan model Noise Reduction (`.onnx`) dapat mencatat alamat IP dan metadata teknis permintaan. Hal ini terjadi di layanan GitHub, bukan data yang dikumpulkan Pensl, dan dijelaskan di [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## App Content

| Bagian | Jawaban |
|---|---|
| Privacy policy | `https://kxrumii.github.io/VOCA/PRIVACY_POLICY` (GitHub Pages dari `docs/`; versi Pensl 2.0.0 otomatis terbit setelah `v2/audio-editor` di-merge ke `main`) |
| Iklan | Tidak ada iklan |
| Akses aplikasi | Semua fitur terbuka tanpa login |
| Target audiens | 13 tahun ke atas. Bukan aplikasi khusus anak |
| Aplikasi berita, pemerintah, keuangan, kesehatan | Bukan |
| Advertising ID | Tidak dipakai |
| Konten buatan pengguna | Tidak ada fitur berbagi publik atau interaksi antarpengguna. Proyek dan rekaman tersimpan lokal |
| Content rating (IARC) | Kuesioner dijawab "tidak" untuk kekerasan, seksual, bahasa kasar, zat terlarang, judi, dan interaksi antarpengguna |

## Deklarasi Foreground Service (tipe `microphone`)

- **Izin:** `FOREGROUND_SERVICE_MICROPHONE`, service `MicrophoneRecordingService` dengan `foregroundServiceType="microphone"`.
- **Kegunaan:** Perekaman suara yang dimulai pengguna tetap berjalan saat layar terkunci atau aplikasi berpindah ke latar belakang, dengan notifikasi status rekaman yang terlihat.
- **Pemicu:** Dimulai dari aksi pengguna di layar Rekam (`RecordingSessionController`) saat aplikasi berada di foreground. Berhenti saat pengguna menghentikan rekaman.
- **Dampak bila dihentikan sistem:** Rekaman terpotong. Berkas audio yang sudah tertulis dipulihkan saat aplikasi dibuka kembali.
- **Video demonstrasi:** Video v1.0.0 (Unlisted) sudah pernah diunggah saat pengajuan 1.0.0. Periksa di Console apakah perlu direkam ulang dengan tampilan Pensl 2.0.0.

## Deklarasi Foreground Service (tipe `mediaProcessing` dan `dataSync`)

Satu service (`ExportService`, menggantikan `StudioProcessingService` dari v1.0.0) dengan `foregroundServiceType="mediaProcessing|dataSync"` di manifest. Pada Android 15 ke atas kode memanggil `startForeground(..., MEDIA_PROCESSING | DATA_SYNC)` langsung ke framework (memperbaiki pemotongan bit `mediaProcessing` oleh `ServiceCompat` pada v1.0.0), pada Android 10–14 memakai `dataSync`, dan di bawah Android 10 tanpa tipe. Play Console perlu dua deklarasi (`mediaProcessing` dan `dataSync`) sesuai manifest.

- **Izin:** `FOREGROUND_SERVICE_MEDIA_PROCESSING` dan `FOREGROUND_SERVICE_DATA_SYNC`.
- **Kegunaan:** Menjaga proses render graf efek, Noise Reduction, ekspor audio (`.wav`, `.flac`, `.mp3`, `.m4a`, `.opus`), dan konversi batch tetap berjalan saat aplikasi berpindah ke latar belakang atau layar mati, dengan notifikasi progres dan tombol Batal.
- **Pemicu:** Dimulai dari aksi pengguna lewat `ExportCoordinator` / layar Ekspor atau Konversi saat aplikasi di foreground. Berhenti otomatis saat selesai, gagal, dibatalkan, atau saat `onTimeout` (Android 14 dan 15+).
- **Dampak bila ditunda atau dihentikan sistem:** Proses ekspor/konversi terhenti dan berkas setengah jadi dibuang. Sumber audio asli dan proyek tidak berubah sehingga pengguna cukup mengulang ekspor. Batas waktu sistem ditangani lewat `onTimeout` dengan notifikasi pemberitahuan.
- **Video demonstrasi:** Video v1.0.0 (Unlisted) sudah pernah diunggah saat pengajuan 1.0.0. Periksa di Console apakah perlu direkam ulang untuk menunjukkan alur ekspor/konversi di Pensl 2.0.0.

## Izin yang Dideklarasikan

Daftar selaras dengan `app/src/main/AndroidManifest.xml` dan `scripts/check_manifest.sh`.

| Izin | Sumber | Keterangan |
|---|---|---|
| `RECORD_AUDIO` | Manifest aplikasi | Runtime permission, diminta saat pengguna mulai merekam |
| `FOREGROUND_SERVICE` | Manifest aplikasi | Diperlukan untuk menjalankan foreground service |
| `FOREGROUND_SERVICE_MICROPHONE` | Manifest aplikasi | `MicrophoneRecordingService` (perekaman latar belakang) |
| `FOREGROUND_SERVICE_MEDIA_PROCESSING` | Manifest aplikasi | `ExportService` pada Android 15+ |
| `FOREGROUND_SERVICE_DATA_SYNC` | Manifest aplikasi | `ExportService` pada Android 10–14 (dan pasangan tipe di Android 15+) |
| `POST_NOTIFICATIONS` | Manifest aplikasi | Opsional (Android 13+); penolakan tidak memblokir rekaman maupun ekspor |
| `INTERNET` | Manifest aplikasi | Hanya untuk mengunduh model Noise Reduction opsional dari GitHub Releases |
| `ACCESS_NETWORK_STATE` | Manifest aplikasi / pustaka | Mendeteksi jaringan berbayar sebelum mengunduh model |
| `WAKE_LOCK` | Manifest aplikasi / pustaka | Menjaga CPU aktif selama ekspor (`ExportService`) dan pemutaran audio |
| `app.project.kel2.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Pustaka (`androidx.core`) | Proteksi internal receiver non-ekspor |
