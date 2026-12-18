# Kebijakan Privasi / Privacy Policy — VOCA

Terakhir diperbarui / Last updated: 18 Desember 2026

---

## Bahasa Indonesia

VOCA adalah aplikasi Android untuk berlatih presentasi dan merekam suara. Aplikasi ini memiliki Mode Latihan dan Mode Record Studio. Perekaman, analisis, dan peredaman noise (fitur **Noise Reduction**) berjalan **sepenuhnya di perangkat pengguna**, tanpa mengirim audio ke server.

### 1. Pengembang dan Kontak

- **Aplikasi:** VOCA (`app.project.kel2`)
- **Pengembang:** Tim Pengembang VOCA, LABKOMIF UIN Bandung.
- **Kontak:** Melalui alamat email kontak developer yang tercantum pada halaman VOCA di Google Play.

### 2. Data dan Izin yang Digunakan

- **Mikrofon (`RECORD_AUDIO`):** Hanya digunakan saat pengguna sendiri memulai perekaman. Audio disimpan di penyimpanan privat aplikasi, lalu dianalisis dan diproses di perangkat.
- **Layanan latar depan mikrofon (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`):** Menjaga perekaman tetap berjalan ketika layar terkunci atau aplikasi berpindah ke latar belakang. Selama itu, notifikasi status perekaman ditampilkan.
- **Layanan latar depan pemrosesan audio (`FOREGROUND_SERVICE_MEDIA_PROCESSING`, `FOREGROUND_SERVICE_DATA_SYNC`) dan `WAKE_LOCK`:** Menjaga pemrosesan rekaman di layar Studio tetap berjalan ketika aplikasi berpindah ke latar belakang atau layar mati. Selama itu, notifikasi progres dengan tombol Batal ditampilkan. Pemrosesan terjadi sepenuhnya di perangkat dan tidak mengirim data apa pun.
- **Notifikasi (`POST_NOTIFICATIONS`):** Untuk menampilkan notifikasi status perekaman dan progres pemrosesan di Android 13 ke atas. Izin ini bersifat opsional. Jika ditolak, perekaman tetap bisa dipakai.
- **Jaringan (`INTERNET`, `ACCESS_NETWORK_STATE`):** Hanya untuk mengunduh model Noise Reduction (berkas `.onnx`) saat pengguna memilih mengunduhnya, serta untuk mengetahui apakah perangkat memakai jaringan berbayar sebelum mengunduh. Berkas diunduh dari GitHub Releases. Seperti layanan web pada umumnya, GitHub dapat mencatat alamat IP dan data teknis permintaan unduhan. VOCA tidak mengirim rekaman suara, naskah, berkas referensi, atau catatan pengguna ke server mana pun.
- **Menjaga perangkat tetap aktif (`WAKE_LOCK`):** Digunakan oleh pemutar audio agar pemutaran tidak terputus.

### 3. Penyimpanan, Pemrosesan, dan Pencadangan

- Rekaman audio, model Noise Reduction yang diunduh, proyek latihan, preset, lampiran referensi (PDF, gambar, audio), penanda, dan catatan disimpan hanya di penyimpanan internal privat aplikasi pada perangkat pengguna.
- VOCA tidak memerlukan akun, tidak memuat SDK iklan atau pelacakan pihak ketiga, dan tidak menjual atau membagikan data pengguna kepada pihak ketiga.
- Pencadangan otomatis dinonaktifkan (`android:allowBackup="false"`, ditambah aturan pengecualian untuk cadangan cloud dan transfer antarperangkat). Data tidak ikut tercadangkan ke cloud maupun berpindah otomatis ke perangkat lain.

### 4. Penyimpanan Data, Ekspor, dan Penghapusan

- Data disimpan di perangkat selama pengguna tidak menghapusnya.
- Pengguna dapat mengekspor hasil audio (`.wav` atau `.m4a`) ke lokasi pilihan sendiri melalui Android Storage Access Framework.
- Pengguna dapat menghapus sesi, proyek, preset, dan model Noise Reduction kapan saja dari dalam aplikasi. Seluruh data aplikasi juga dapat dihapus lewat Pengaturan Android (*Clear Storage*) atau dengan mencopot pemasangan aplikasi.

### 5. Anak-anak

VOCA tidak ditujukan khusus bagi anak-anak dan tidak mengumpulkan data pribadi dari siapa pun.

### 6. Perubahan Kebijakan

Perubahan pada kebijakan ini akan dicantumkan di halaman ini beserta tanggal pembaruannya.

---

## English

VOCA is an Android app for presentation practice and voice recording, with a Practice Mode and a Record Studio Mode. Recording, analysis, and noise reduction (the **Noise Reduction** feature) run **entirely on the user's device**, and no audio is sent to any server.

### 1. Developer and Contact

- **App:** VOCA (`app.project.kel2`)
- **Developer:** VOCA Development Team, LABKOMIF UIN Bandung.
- **Contact:** Through the developer contact email address listed on VOCA's Google Play page.

### 2. Data and Permissions Used

- **Microphone (`RECORD_AUDIO`):** Used only when the user starts a recording. Audio is saved in the app's private storage, then analyzed and processed on the device.
- **Microphone foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`):** Keeps a recording running while the screen is locked or the app is in the background. A recording status notification is shown during that time.
- **Audio processing foreground service (`FOREGROUND_SERVICE_MEDIA_PROCESSING`, `FOREGROUND_SERVICE_DATA_SYNC`) and `WAKE_LOCK`:** Keeps the processing of a recording in the Studio screen running while the app is in the background or the screen is off. A progress notification with a Cancel button is shown during that time. Processing happens entirely on the device and sends no data anywhere.
- **Notifications (`POST_NOTIFICATIONS`):** Used to show the recording status and processing progress notifications on Android 13 and above. This permission is optional. If it is declined, recording still works.
- **Network (`INTERNET`, `ACCESS_NETWORK_STATE`):** Used only to download the Noise Reduction models (`.onnx` files) when the user chooses to download them, and to detect a metered connection before downloading. Files are downloaded from GitHub Releases. As with any web service, GitHub may log the IP address and technical details of the download request. VOCA does not send voice recordings, scripts, reference files, or notes to any server.
- **Keep device awake (`WAKE_LOCK`):** Used by the audio player so that playback is not interrupted.

### 3. Storage, Processing, and Backup

- Audio recordings, downloaded Noise Reduction models, practice projects, presets, reference attachments (PDF, image, audio), markers, and notes are stored only in the app's private internal storage on the user's device.
- VOCA requires no account, contains no third-party advertising or tracking SDKs, and does not sell or share user data with third parties.
- Automatic backup is disabled (`android:allowBackup="false"`, plus exclusion rules for cloud backup and device-to-device transfer). Data is neither backed up to the cloud nor transferred automatically to another device.

### 4. Data Retention, Export, and Deletion

- Data stays on the device until the user deletes it.
- Users can export processed audio (`.wav` or `.m4a`) to a location of their choice through the Android Storage Access Framework.
- Users can delete sessions, projects, presets, and Noise Reduction models at any time from within the app. All app data can also be removed through Android Settings (*Clear Storage*) or by uninstalling the app.

### 5. Children

VOCA is not directed at children and does not collect personal data from anyone.

### 6. Changes to This Policy

Changes to this policy will be posted on this page together with the updated date.
