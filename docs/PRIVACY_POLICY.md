# Kebijakan Privasi / Privacy Policy — VOCA

> **Status dokumen:** Diselaraskan dengan arsitektur terpadu VOCA (`app.project.kel2`: Mode Latihan & Mode Record Studio, 100% pemrosesan audio offline). Wajib ditinjau ulang terhadap *merged manifest* sebelum submit final ke Google Play Console.

Terakhir diperbarui / Last updated: 10 Desember 2026

---

## Bahasa Indonesia

VOCA adalah aplikasi Android terpadu untuk latihan vokal/presentasi (Mode Latihan) dan perekaman studio jernih (Mode Record Studio) yang seluruh pemrosesan audionya berjalan **100% lokal di perangkat (*on-device / offline*)**.

### 1. Identitas Pengembang & Kontak
- **Aplikasi:** VOCA (`app.project.kel2`)
- **Tim Pengembang:** Tim Pengembang VOCA — LABKOMIF UIN Bandung
- **Kontak:** Silakan hubungi tim pengembang melalui repositori proyek atau alamat email kontak resmi yang dicantumkan pada halaman Google Play Store VOCA.

### 2. Data & Izin yang Diakses
- **Mikrofon (`RECORD_AUDIO`):** Digunakan hanya ketika pengguna secara aktif memulai perekaman pada Mode Latihan maupun Mode Record Studio untuk merekam audio PCM 48 kHz mono ke penyimpanan privat aplikasi serta melakukan analisis sinyal dan pembersihan noise secara lokal.
- **Foreground Service Mikrofon (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`):** Digunakan agar sesi perekaman yang sedang berlangsung tetap stabil ketika layar terkunci atau aplikasi berada di latar belakang, disertai notifikasi status aktif/jeda.
- **Notifikasi (`POST_NOTIFICATIONS`, opsional pada Android 13+):** Digunakan untuk menampilkan notifikasi status perekaman pada *notification drawer*. Penolakan izin ini tidak mencegah fungsi perekaman lokal.
- **Akses Jaringan (`INTERNET`):** Digunakan **secara eksklusif** ketika pengguna memilih untuk mengunduh file model AI Denoiser offline (`.onnx`, seperti GTCRN, DPDFNet, atau MossFormer2) ke penyimpanan privat perangkat (`filesDir/models/`). VOCA **tidak** mengirim, mengunggah, atau membagikan rekaman suara, skrip latihan, file referensi, maupun catatan pengguna ke server mana pun.

### 3. Penyimpanan, Pemrosesan & Pencadangan Data
- Rekaman audio (`.wav`), file model AI yang diunduh (`.onnx`), proyek latihan, preset custom, referensi lampiran (PDF/gambar/audio), penanda linimasa, dan catatan evaluasi disimpan secara eksklusif di penyimpanan internal privat aplikasi pada perangkat pengguna.
- VOCA tidak mewajibkan pembuatan akun, tidak mengandung pelacakan analitik/iklan pihak ketiga, dan tidak menjual atau membagikan data pengguna kepada pihak ketiga.
- Konfigurasi pencadangan menetapkan `android:allowBackup="false"` serta aturan *exclude-all* (`root`, `file`, `database`, `sharedpref`, `external`) pada `backup_rules.xml` dan `data_extraction_rules.xml`, sehingga tidak ada data latihan atau rekaman yang dicadangkan ke cloud maupun ditransfer antarperangkat secara otomatis.

### 4. Retensi, Export & Penghapusan Data
- Seluruh data disimpan di perangkat selama pengguna memilih untuk mempertahankannya.
- Pengguna dapat mengekspor hasil audio studio (`.wav` atau `.m4a`) secara eksplisit melalui Android Storage Access Framework (SAF) ke lokasi yang dipilih sendiri.
- Pengguna dapat menghapus sesi rekaman, proyek, preset custom, model AI yang telah diunduh, atau seluruh data aplikasi kapan saja melalui kontrol hapus di dalam aplikasi maupun menu Pengaturan Android (*Clear Storage* / *Uninstall*).

---

## English

VOCA is a unified Android application for vocal/presentation practice (Practice Mode) and clean vocal recording (Record Studio Mode) whose audio recording, analysis, and AI denoising run **100% locally on-device**.

### 1. Developer Identity & Contact
- **Application:** VOCA (`app.project.kel2`)
- **Developer Team:** VOCA Development Team — LABKOMIF UIN Bandung
- **Contact:** Please reach the development team through the project repository or the official developer contact email listed on the VOCA Google Play Store page.

### 2. Data & Permissions Accessed
- **Microphone (`RECORD_AUDIO`):** Used solely when the user explicitly starts recording in Practice Mode or Record Studio Mode to capture 48 kHz mono PCM audio into app-private storage and perform on-device signal analysis and noise reduction.
- **Microphone Foreground Service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`):** Used to keep active recording sessions reliable when the screen is locked or the app moves to the background, accompanied by a persistent status notification.
- **Notifications (`POST_NOTIFICATIONS`, optional on Android 13+):** Used to display the active/paused recording notification in the notification drawer. Declining this permission does not block local recording.
- **Network Access (`INTERNET`):** Used **exclusively** when the user explicitly chooses to download offline AI Denoiser model files (`.onnx`, such as GTCRN, DPDFNet, or MossFormer2) into private app storage (`filesDir/models/`). VOCA **never** uploads, transmits, or shares user voice recordings, scripts, reference files, or notes to any external server.

### 3. Data Storage, Processing & Backup
- Audio recordings (`.wav`), downloaded AI models (`.onnx`), practice projects, custom presets, attached references (PDF/image/audio), timeline markers, and evaluation notes are stored strictly in app-private internal storage on the user's device.
- VOCA requires no account, contains no third-party advertising or tracking SDKs, and does not sell or share user data with third parties.
- The manifest sets `android:allowBackup="false"` and exclude-all rules (`root`, `file`, `database`, `sharedpref`, `external`) in `backup_rules.xml` and `data_extraction_rules.xml`, preventing automatic cloud backup and device-to-device data transfer.

### 4. Data Retention, Export & Deletion
- All practice and studio data remains on the user's device for as long as the user keeps it.
- Users may explicitly export processed studio audio (`.wav` or `.m4a`) via the Android Storage Access Framework (SAF) to a destination of their choice.
- Users have full control to delete individual sessions, projects, custom presets, downloaded AI models, or all app data at any time through in-app delete actions or Android Settings (*Clear Storage* / *Uninstall*).
