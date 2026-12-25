# Kebijakan Privasi / Privacy Policy — Pensl (sebelumnya VOCA)

Terakhir diperbarui / Last updated: 25 Desember 2026 / December 25, 2026

---

## Bahasa Indonesia

Pensl (sebelumnya VOCA) adalah aplikasi Android untuk merekam audio, meredam kebisingan (fitur **Noise Reduction**), merangkai efek audio dengan node editor, dan mengonversi format berkas audio secara batch. Perekaman, pemrosesan efek, dan konversi berjalan **sepenuhnya di perangkat pengguna**, tanpa mengirim audio ke server.

### 1. Pengembang dan Kontak

- **Aplikasi:** Pensl (`app.project.kel2`, sebelumnya VOCA)
- **Pengembang:** Tim Pengembang VOCA / Pensl.
- **Kontak:** Melalui alamat email kontak developer yang tercantum pada halaman Pensl di Google Play.

### 2. Data dan Izin yang Digunakan

- **Mikrofon (`RECORD_AUDIO`):** Hanya digunakan saat pengguna memulai perekaman. Audio disimpan di penyimpanan privat aplikasi, lalu diputar dan diolah langsung di perangkat.
- **Layanan latar depan mikrofon (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`):** Menjaga perekaman tetap berjalan ketika layar terkunci atau aplikasi berpindah ke latar belakang. Selama itu, notifikasi status perekaman ditampilkan.
- **Layanan latar depan pemrosesan audio (`FOREGROUND_SERVICE_MEDIA_PROCESSING`, `FOREGROUND_SERVICE_DATA_SYNC`) dan `WAKE_LOCK`:** Menjaga proses Noise Reduction, render efek, ekspor, dan konversi batch tetap berjalan saat aplikasi berpindah ke latar belakang atau layar mati. Selama itu, notifikasi progres dengan tombol Batal ditampilkan. Seluruh pemrosesan terjadi di perangkat.
- **Notifikasi (`POST_NOTIFICATIONS`):** Menampilkan status perekaman serta progres pemrosesan dan ekspor pada Android 13 ke atas. Izin ini bersifat opsional. Jika ditolak, perekaman dan pengolahan audio tetap dapat digunakan.
- **Jaringan (`INTERNET`, `ACCESS_NETWORK_STATE`):** Hanya digunakan untuk mengunduh model Noise Reduction (berkas `.onnx`) apabila pengguna memilih mengunduhnya, serta mendeteksi jaringan berbayar sebelum mengunduh. Berkas diunduh dari GitHub Releases. Seperti layanan web pada umumnya, GitHub dapat mencatat alamat IP dan data teknis permintaan unduhan. Pensl tidak mengirim rekaman, berkas impor, proyek, atau pengaturan pengguna ke server mana pun.
- **Menjaga perangkat tetap aktif (`WAKE_LOCK`):** Digunakan oleh layanan pemrosesan dan pemutar audio agar pekerjaan tidak terputus.

### 3. Penyimpanan, Pemrosesan, dan Pencadangan

- Rekaman audio, berkas impor, cache sementara, proyek graf efek, preset pengguna, dan model Noise Reduction disimpan hanya di penyimpanan internal privat aplikasi pada perangkat pengguna.
- Pensl tidak memerlukan akun, tidak memuat SDK iklan atau analitik pihak ketiga, dan tidak menjual maupun membagikan data pengguna kepada pihak ketiga.
- Pencadangan otomatis dinonaktifkan (`android:allowBackup="false"`, disertai aturan pengecualian cadangan cloud dan transfer antarperangkat). Data tidak ikut dicadangkan ke cloud maupun dipindahkan otomatis ke perangkat lain.

### 4. Penyimpanan Data, Ekspor, dan Penghapusan

- Data tersimpan di perangkat selama pengguna tidak menghapusnya.
- Pengguna dapat mengekspor hasil audio (`.wav`, `.flac`, `.mp3`, `.m4a`, atau `.opus`) ke folder pilihan sendiri melalui Android Storage Access Framework.
- Pengguna dapat menghapus proyek, cache pemrosesan, dan model Noise Reduction kapan saja dari dalam aplikasi. Seluruh data aplikasi juga dapat dihapus melalui Pengaturan Android (*Clear Storage*) atau dengan mencopot pemasangan aplikasi.

### 5. Anak-anak

Pensl tidak ditujukan khusus bagi anak-anak dan tidak mengumpulkan data pribadi dari siapa pun.

### 6. Perubahan Kebijakan

Perubahan pada kebijakan ini akan dicantumkan di halaman ini beserta tanggal pembaruannya.

---

## English

Pensl (formerly VOCA) is an Android app for recording audio, reducing noise (**Noise Reduction**), building audio effect chains with a node editor, and batch-converting audio files. Recording, effect processing, and conversion run **entirely on the user's device**, and no audio is sent to any server.

### 1. Developer and Contact

- **App:** Pensl (`app.project.kel2`, formerly VOCA)
- **Developer:** VOCA / Pensl Development Team.
- **Contact:** Through the developer contact email address listed on Pensl's Google Play page.

### 2. Data and Permissions Used

- **Microphone (`RECORD_AUDIO`):** Used only when the user starts recording. Audio is stored inside private app storage and processed locally on the device.
- **Microphone foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`):** Keeps recording active when the screen is locked or the app moves to the background, showing a recording notification.
- **Processing foreground service (`FOREGROUND_SERVICE_MEDIA_PROCESSING`, `FOREGROUND_SERVICE_DATA_SYNC`) and `WAKE_LOCK`:** Keeps Noise Reduction, effect rendering, export, and batch conversion running in the background or when the screen turns off, showing a progress notification with a Cancel button. All processing happens locally on the device.
- **Notifications (`POST_NOTIFICATIONS`):** Displays recording status and processing/export progress on Android 13 and above. This permission is optional; recording and editing remain usable if denied.
- **Network (`INTERNET`, `ACCESS_NETWORK_STATE`):** Used solely to optionally download Noise Reduction models (`.onnx`) when requested by the user and to warn about metered networks before downloading. Models are hosted on GitHub Releases. As with standard web hosting, GitHub may log the IP address and technical request metadata. Pensl never transmits audio recordings, imported files, projects, or user settings to any server.
- **Keep awake (`WAKE_LOCK`):** Used by processing services and playback so active jobs are not interrupted.

### 3. Storage, Processing, and Backup

- Recordings, imported media, temporary caches, effect graphs, user presets, and downloaded Noise Reduction models are stored only in private internal app storage on the device.
- Pensl requires no account, contains no ads or third-party analytics SDKs, and does not sell or share user data.
- Automatic cloud backup and device-to-device transfer are disabled (`android:allowBackup="false"` with backup and data-extraction exclusion rules).

### 4. Retention, Export, and Deletion

- Data stays on the device until deleted by the user.
- Users can export processed audio (`.wav`, `.flac`, `.mp3`, `.m4a`, or `.opus`) to any chosen location via Android Storage Access Framework.
- Users can delete projects, processing caches, and Noise Reduction models anytime inside the app. All app data can also be cleared via Android Settings (*Clear Storage*) or by uninstalling the app.

### 5. Children

Pensl is not directed at children and does not collect personal information from anyone.

### 6. Changes to This Policy

Updates to this policy will be posted on this page with a revised update date.
