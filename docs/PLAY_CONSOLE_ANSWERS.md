# Draf Jawaban Play Console — VOCA

Draf isian Data Safety dan App Content, disusun dari merged manifest dan kode di `main` (diaudit otomatis oleh `scripts/check_manifest.sh`). Diperiksa ulang terhadap AAB 1.0.0 pada 20 Desember 2026 (#108). Bagian yang belum terbukti ditandai **Belum terbukti**.

## Urutan pengisian di Play Console

1. **Store settings:** kategori aplikasi dan **email kontak developer** (wajib, dan dirujuk privacy policy sebagai kontak).
2. **App content:** kebijakan privasi, iklan, akses aplikasi, content rating, target audiens, aplikasi berita, Data safety, dan deklarasi foreground service.
3. **Store listing:** teks dari `docs/store-assets/listing-id.md` dan `listing-en.md`, ikon 512, feature graphic 1024×500, dan screenshot.

Isian dilakukan sendiri oleh pemilik akun. Pernyataan di formulir ini atas nama pengembang.

## Data Safety

| Pertanyaan | Jawaban | Dasar |
|---|---|---|
| Apakah aplikasi mengumpulkan atau membagikan data pengguna yang diperlukan? | Tidak | Audio, naskah, referensi, dan catatan hanya diproses dan disimpan di perangkat. Tidak ada SDK analitik, iklan, atau crash reporting. |
| Apakah semua data pengguna dienkripsi saat transit? | Tidak berlaku | Tidak ada data pengguna yang dikirim. Unduhan model Noise Reduction memakai HTTPS. |
| Apakah pengguna bisa meminta data dihapus? | Tidak berlaku | Tidak ada akun dan tidak ada data di server. Data lokal bisa dihapus dari dalam aplikasi atau lewat Clear Storage. |

Catatan: GitHub yang menyajikan unduhan model (GitHub Releases) dapat mencatat alamat IP permintaan. Itu terjadi di layanan mereka, bukan data yang dikumpulkan VOCA, dan dijelaskan di privacy policy bagian Data dan Izin.

## App Content

| Bagian | Jawaban |
|---|---|
| Privacy policy | `https://kxrumii.github.io/VOCA/PRIVACY_POLICY` (GitHub Pages dari `docs/`, sudah aktif dan dicek 20 Desember 2026) |
| Iklan | Tidak ada iklan |
| Akses aplikasi | Semua fitur terbuka tanpa login |
| Target audiens | 13 tahun ke atas. Bukan aplikasi untuk anak |
| Aplikasi berita, pemerintah, keuangan, kesehatan | Bukan |
| Advertising ID | Tidak dipakai |
| Konten buatan pengguna | Tidak ada yang dibagikan. Rekaman tersimpan lokal |
| Content rating (IARC) | Kuesioner dijawab "tidak" untuk kekerasan, seksual, bahasa kasar, zat terlarang, judi, dan interaksi antarpengguna. Perkiraan hasil: untuk semua umur |

## Deklarasi Foreground Service (tipe microphone)

- **Izin:** `FOREGROUND_SERVICE_MICROPHONE`, service `MicrophoneRecordingService` dengan `foregroundServiceType="microphone"`.
- **Kegunaan:** Perekaman suara yang dimulai pengguna sendiri tetap berjalan saat layar terkunci atau aplikasi berpindah ke latar belakang, dengan notifikasi status rekaman yang terlihat.
- **Pemicu:** Dimulai dari aksi pengguna di layar Record (`RecordingSessionController`), dengan aplikasi di foreground (`uidState: TOP` di log sistem saat diuji). Berhenti saat pengguna menghentikan rekaman.
- **Dampak bila dihentikan sistem:** Rekaman terpotong. Berkas yang sudah tertulis dipulihkan saat aplikasi dibuka kembali.
- **Video demonstrasi:** Dibutuhkan Play Console untuk deklarasi ini (mulai rekam, kunci layar, buka notifikasi, hentikan). Belum dibuat. Direkam di build rilis setelah semuanya siap.

## Deklarasi Foreground Service (tipe mediaProcessing dan dataSync)

Satu service (`StudioProcessingService`) dengan `foregroundServiceType="mediaProcessing|dataSync"` di manifest. Kode meminta `mediaProcessing|dataSync` di Android 15 ke atas, `dataSync` di Android 10 sampai 14, dan tanpa tipe di bawah itu. Play Console perlu dua deklarasi (`mediaProcessing` dan `dataSync`) dengan isian yang sama, sesuai manifest.

> **Catatan build 1.0.0:** di Android 15 ke atas sistem hanya mencatat `dataSync` (`types=0x1`). Penyebabnya `ServiceCompat.startForeground` di `androidx.core` yang memotong bit `mediaProcessing` (terbukti di emulator Android 17 dan konsisten dengan HP Android 16). Fungsi pemrosesan tidak terganggu. Perbaikan ada di #104 (1.0.1). Android 15 belum diuji.

- **Izin:** `FOREGROUND_SERVICE_MEDIA_PROCESSING` dan `FOREGROUND_SERVICE_DATA_SYNC`.
- **Kegunaan:** Memproses rekaman di layar Studio (pengurangan noise dan perapian suara) yang pada rekaman panjang bisa memakan beberapa menit sampai puluhan menit. Proses tetap berjalan saat pengguna berpindah aplikasi atau layar mati, dengan notifikasi berisi progres dan tombol Batal.
- **Pemicu:** Dimulai dari aksi pengguna di layar Studio (`RecordStudioSessionViewModel`) dengan aplikasi di foreground. Berhenti sendiri saat selesai, gagal, atau dibatalkan.
- **Dampak bila ditunda atau dihentikan sistem:** Pemrosesan terhenti dan hasil setengah jadi dibuang. Rekaman asli tidak berubah, jadi pengguna cukup memproses ulang. Batas waktu sistem (sekitar 6 jam per 24 jam) ditangani lewat `onTimeout` dengan menghentikan proses dan memberi tahu pengguna.
- **Video demonstrasi:** Dibutuhkan untuk kedua deklarasi dan bisa memakai satu rekaman layar: buka Studio, tekan proses, pindah ke aplikasi lain, tarik notifikasi progres, kembali ke VOCA. Belum dibuat.

## Izin yang Dideklarasikan

| Izin | Sumber | Keterangan |
|---|---|---|
| `RECORD_AUDIO` | Manifest aplikasi | Runtime permission, diminta saat pengguna mulai merekam |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Manifest aplikasi | Lihat deklarasi di atas |
| `POST_NOTIFICATIONS` | Manifest aplikasi | Opsional, penolakan tidak menghalangi rekaman |
| `FOREGROUND_SERVICE_MEDIA_PROCESSING`, `FOREGROUND_SERVICE_DATA_SYNC` | Manifest aplikasi | Lihat deklarasi pemrosesan Studio di atas |
| `INTERNET` | Manifest aplikasi | Hanya untuk mengunduh model Noise Reduction |
| `ACCESS_NETWORK_STATE` | Manifest aplikasi | Mendeteksi jaringan berbayar sebelum mengunduh |
| `WAKE_LOCK` | Manifest aplikasi dan library (Media3) | Menjaga CPU tetap aktif selama pemrosesan Studio (dengan batas waktu) dan pemutaran audio |
