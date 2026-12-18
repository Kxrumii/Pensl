# Draf Jawaban Play Console — VOCA

Draf isian Data Safety dan App Content, disusun dari merged manifest dan kode di `main` (diaudit otomatis oleh `scripts/check_manifest.sh`). Isian final tetap diperiksa ulang terhadap build yang diunggah.

## Data Safety

| Pertanyaan | Jawaban | Dasar |
|---|---|---|
| Apakah aplikasi mengumpulkan atau membagikan data pengguna yang diperlukan? | Tidak | Audio, naskah, referensi, dan catatan hanya diproses dan disimpan di perangkat. Tidak ada SDK analitik, iklan, atau crash reporting. |
| Apakah semua data pengguna dienkripsi saat transit? | Tidak berlaku | Tidak ada data pengguna yang dikirim. Unduhan paket Peredam Noise memakai HTTPS. |
| Apakah pengguna bisa meminta data dihapus? | Tidak berlaku | Tidak ada akun dan tidak ada data di server. Data lokal bisa dihapus dari dalam aplikasi atau lewat Clear Storage. |

Catatan: GitHub yang menyajikan unduhan paket (GitHub Releases) dapat mencatat alamat IP permintaan. Itu terjadi di layanan mereka, bukan data yang dikumpulkan VOCA, dan dijelaskan di privacy policy bagian Data dan Izin.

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

## Izin yang Dideklarasikan

| Izin | Sumber | Keterangan |
|---|---|---|
| `RECORD_AUDIO` | Manifest aplikasi | Runtime permission, diminta saat pengguna mulai merekam |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Manifest aplikasi | Lihat deklarasi di atas |
| `POST_NOTIFICATIONS` | Manifest aplikasi | Opsional, penolakan tidak menghalangi rekaman |
| `INTERNET` | Manifest aplikasi | Hanya untuk mengunduh paket Peredam Noise |
| `ACCESS_NETWORK_STATE` | Library | Mendeteksi jaringan berbayar sebelum mengunduh |
| `WAKE_LOCK` | Library (Media3) | Menjaga pemutaran audio tetap berjalan |
