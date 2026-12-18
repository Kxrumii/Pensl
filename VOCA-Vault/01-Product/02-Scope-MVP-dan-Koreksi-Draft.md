---
title: "Scope MVP & Audit Koreksi dari Draf LPA"
tags: [voca, mvp, scope, audit]
status: needs-review
---

# Scope MVP & Koreksi Teknis dari Draf Sebelumnya

Kembali ke [[README|Beranda VOCA]].

## 1. Batas MVP yang Disarankan

Rencana awal memasukkan banyak fitur AI/analisis sebagai kewajiban. Untuk tim tiga orang dan asumsi jadwal 10–12 minggu, pisahkan fitur inti dari fitur yang baru boleh masuk setelah *proof of concept* (PoC). Jangan biarkan kegagalan STT menggagalkan aplikasi inti.

| MVP inti (prioritas) | Bersyarat PoC / keputusan | Di luar MVP |
|---|---|---|
| CRUD proyek presentasi, target durasi, dan *cue cards*. | STT lokal `sherpa-onnx` + Whisper Tiny/Base setelah benchmark Bahasa Indonesia, RAM, waktu proses, ukuran, lisensi, dan native dependency lolos. | Analisis kamera, kontak mata, gestur, ekspresi wajah. |
| Perekaman `AudioRecord` PCM + microphone Foreground Service, lifecycle yang aman, Pause/Resume, dan layar mati. | WPM sesi setelah definisi durasi dan kualitas transkrip disetujui; jangan menampilkan metrik bila STT gagal. | Transkripsi kata-per-kata secara real-time saat pengguna berbicara. |
| Playback lokal, layar review dasar, waveform, catatan timestamp manual, dan riwayat sesi. | Kandidat *filler* leksikal setelah precision/recall diuji pada ucapan spontan berlabel; kata kontekstual memerlukan review. | Cloud sync, akun pengguna, leaderboard, atau backend pada MVP. |
| Level sinyal relatif dan marker jeda hening panjang setelah diuji pada beberapa perangkat/ruangan. | Insight pitch/prosodi deskriptif setelah validasi; skor monoton 0–100 tidak masuk baseline. | Generator naskah presentasi berbasis LLM online. |
| Penyimpanan privat, penghapusan file/database yang benar, dan kebijakan backup yang eksplisit. | Penanda segmen voiced panjang hanya sebagai kandidat eksperimental, bukan hitungan filler. | Dukungan multi-bahasa di luar Bahasa Indonesia. |
| Kalibrasi noise sederhana bila terbukti membantu hasil VAD. | Model delivery: pilih satu dari in-app downloader atau Play Asset Delivery setelah mengukur UX dan artefak. | Audio trimmer, ekspor PDF, berbagi langsung ke media sosial, gamifikasi/notifikasi agresif. |

**Catatan:** grafik tren WPM/filler baru masuk setelah definisi metrik dan kualitas datanya stabil. Fitur yang bersyarat PoC tidak boleh dipasarkan sebagai kemampuan yang sudah akurat sebelum acceptance criteria dipenuhi.

---

## 2. Daftar Koreksi Kritis dari Draf `LPA` Sebelumnya

Draf sebelumnya (`LPA-01` s.d. `LPA-18`) memiliki struktur manajemen proyek yang sangat rapi, tetapi memuat beberapa kekeliruan teknis dan pergeseran produk yang **wajib dikoreksi** pada proyek VOCA:

| Aspek | Draf `LPA` Sebelumnya | Koreksi Wajib di `VOCA` | Alasan Teknis |
|---|---|---|---|
| **Mesin Analisis Inti** | Hanya `MediaRecorder` (.m4a) + refleksi manual 100%. | **`AudioRecord` (PCM 16 kHz -> `.wav`) + DSP Kotlin + `sherpa-onnx` (Whisper INT8)**. | Tanpa analisis otomatis, produk terlalu tipis perbedaannya dari perekam suara standar + catatan. `MediaRecorder` tidak memberi akses ke aliran sampel audio mentah untuk analisis *pitch*/gumaman. |
| **AGP vs Target SDK 36** | Mencantumkan `targetSdk = 36` dengan **AGP 8.5.1+**. | Kunci minimum pada **AGP 8.9.1 / 8.10+** (sesuai dukungan resmi Android 16 / API 36). | AGP 8.5.x berhenti pada dukungan API 35 dan akan gagal/memberi error saat menargetkan SDK 36. |
| **Framework UI** | Tidak eksplisit mengunci Compose atau XML Views. | Kunci mutlak pada **Jetpack Compose (Material 3) + Navigation Compose**. | Mencegah anggota tim menulis UI dengan paradigma yang berbeda-beda. |
| **Izin Notifikasi** | Draf memperlakukan `POST_NOTIFICATIONS` sebagai wajib untuk merekam. | `POST_NOTIFICATIONS` bukan prasyarat untuk memulai FGS. Permission mikrofon dan deklarasi FGS `microphone` tetap wajib; FGS tetap harus mengirim notifikasi. | Bila izin notifikasi ditolak, pemberitahuan FGS dapat tidak muncul di notification drawer tetapi tetap terlihat lewat Task Manager. Jangan blokir rekaman hanya karena izin notifikasi ditolak. |
| **Pemutar Audio** | Membiarkan pilihan bebas antara `MediaPlayer` atau `Media3`. | Gunakan **Media3 ExoPlayer** sebagai baseline modern. | Media3 menyediakan integrasi playback, kontrol kecepatan, dan Audio Focus yang sesuai kebutuhan; hindari klaim bahwa `MediaPlayer` sama sekali tidak mampu melakukan seek atau speed control. |
| **Akurasi Durasi (*Time Drift*)** | Mengandalkan timer UI terpisah saat *Pause/Resume*. | Hitung durasi aktual dari **jumlah *frame* PCM yang tertulis ke file `.wav`** (atau metadata audio final). | Timer *coroutine* UI rentan meleset 1–3 detik setelah beberapa kali *pause/resume*, membuat penanda *timestamp* meleset dari audio aslinya. |
| **Lokasi Penyimpanan** | Masih ragu antara `filesDir` atau `getExternalFilesDir`. | Gunakan **`context.filesDir/recordings/`** dan **`context.filesDir/models/`** sebagai baseline. | Direktori privat aplikasi tidak membutuhkan izin storage umum. Namun, file tersebut tetap harus diaudit terhadap aturan Auto Backup; local storage tidak otomatis berarti data tidak pernah dicadangkan. |
| **Status Play Store** | Berakhir pada dokumen rencana *Closed Testing* dan rilis artefak. | **Wajib dipublikasikan di Google Play Store Production.** Akun developer sudah tersedia; jalur testing/Production access diverifikasi berdasarkan status akun aktual. | AAB yang siap diunggah belum memenuhi target proyek. Syarat 12 tester opted-in terus-menerus selama 14 hari hanya berlaku untuk akun developer personal yang dibuat setelah 13 November 2023; jangan digeneralisasi ke semua akun. |


## 3. Batas Fitur yang Perlu Diperjelas

| Istilah/Fitur | Rekomendasi batas MVP | Mengapa perlu diputuskan |
|---|---|---|
| Cue cards | Kartu poin ringkas yang dapat digeser saat latihan | Sudah sesuai dengan issue VOCA-04 dan VOCA-08. |
| Teleprompter | Jangan disebut teleprompter kecuali ada naskah penuh dan perilaku scroll yang jelas | Viewer kartu manual bukan teleprompter otomatis. Istilah yang salah akan membentuk ekspektasi produk yang tidak dipenuhi. |
| Skor monoton | Jadikan insight eksperimental, bukan nilai performa yang pasti | Pitch variability saja tidak cukup untuk menilai seluruh prosodi atau kualitas presentasi. |
| Filler akustik | Tampilkan kandidat/indikasi untuk ditinjau, bukan hitungan definitif pada MVP awal | Algoritma berbasis durasi voiced + pitch stabil berisiko menandai vokal biasa sebagai filler. |
| WPM tanpa STT | Jangan menyebut SPM sebagai WPM | Estimasi suku kata per menit bukan hitungan kata per menit. |
| Grafik progres | Tampilkan metrik yang sudah cukup stabil dan definisinya konsisten | Metrik yang belum tervalidasi dapat membuat tren kemajuan menyesatkan. |

## 4. Urutan MVP yang lebih aman

1. **Fondasi yang harus berfungsi:** proyek presentasi, cue cards, perekaman yang tahan lifecycle, playback, penyimpanan dan penghapusan yang benar.
2. **Analisis dasar yang dapat diuji:** level sinyal relatif, VAD/jeda, durasi, dan waveform.
3. **STT Bahasa Indonesia:** ditambahkan setelah PoC menunjukkan model layak pada perangkat target dan transkrip cukup baik untuk perhitungan kata.
4. **Fitur interpretatif:** filler otomatis dan skor monoton hanya dipromosikan setelah false positive/false negative diukur.

Urutan ini tidak mengubah visi VOCA. Tujuannya menghindari situasi ketika fitur AI yang paling tidak pasti menghambat seluruh aplikasi.
