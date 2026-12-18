# Draf Jawaban Play Console — VOCA

Draf isian Data Safety dan App Content, disusun dari merged manifest dan kode di `main` (diaudit otomatis oleh `scripts/check_manifest.sh`). Isian final tetap diperiksa ulang terhadap build yang diunggah.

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
| Privacy policy | URL GitHub Pages dari `docs/PRIVACY_POLICY.md` (aktif setelah PR ini di-merge dan Pages diaktifkan) |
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
- **Pemicu:** Hanya dimulai dari Activity yang sedang terlihat setelah pengguna menekan tombol rekam. Berhenti saat pengguna menghentikan rekaman.
- **Dampak bila dihentikan sistem:** Rekaman terpotong. Berkas yang sudah tertulis dipulihkan saat aplikasi dibuka kembali.
- **Video demonstrasi:** Dibutuhkan Play Console untuk deklarasi ini (mulai rekam, kunci layar, buka notifikasi, hentikan). Belum dibuat.

## Deklarasi Foreground Service (tipe mediaProcessing dan dataSync)

Satu service (`StudioProcessingService`) dengan `foregroundServiceType="mediaProcessing|dataSync"`. Android 15 ke atas memakai `mediaProcessing`, Android 14 ke bawah memakai `dataSync`, sehingga Play Console perlu dua deklarasi dengan isian yang sama.

- **Izin:** `FOREGROUND_SERVICE_MEDIA_PROCESSING` dan `FOREGROUND_SERVICE_DATA_SYNC`.
- **Kegunaan:** Memproses rekaman di layar Studio (pengurangan noise dan perapian suara) yang pada rekaman panjang bisa memakan beberapa menit sampai puluhan menit. Proses tetap berjalan saat pengguna berpindah aplikasi atau layar mati, dengan notifikasi berisi progres dan tombol Batal.
- **Pemicu:** Hanya dimulai dari Activity yang sedang terlihat setelah pengguna menekan tombol proses di layar Studio. Berhenti sendiri saat selesai, gagal, atau dibatalkan.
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
| `ACCESS_NETWORK_STATE` | Library | Mendeteksi jaringan berbayar sebelum mengunduh |
| `WAKE_LOCK` | Manifest aplikasi dan library (Media3) | Menjaga CPU tetap aktif selama pemrosesan Studio (dengan batas waktu) dan pemutaran audio |
