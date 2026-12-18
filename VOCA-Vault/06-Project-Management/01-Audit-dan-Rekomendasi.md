---
title: "Audit dan Rekomendasi Rencana VOCA"
type: project-audit
status: reviewed-with-open-decisions
reviewed: 2026-12-02
tags: [voca, audit, architecture-review, product-review]
---

# Audit dan Rekomendasi Rencana VOCA

Kembali ke [[README|Beranda VOCA]].

## Kesimpulan umum

Rencana VOCA punya arah teknis yang menarik dan jauh lebih kuat daripada aplikasi perekam suara sederhana. Kombinasi cue cards, rekaman privat, review audio, dan analisis bahasa Indonesia berpotensi membentuk produk yang jelas.

Namun, rancangan saat ini **terlalu cepat mengunci algoritma dan angka performa yang belum dibuktikan**. Risiko terbesar bukan Jetpack Compose atau Room; risiko terbesar adalah menjanjikan pengukuran kualitas bicara yang sebenarnya belum dapat diukur secara andal oleh metode yang ditulis.

Rekomendasi utama: pertahankan arah Android native + local-first, tetapi turunkan klaim fitur analisis menjadi *candidate insights* sampai PoC dan evaluasi data membuktikan akurasinya. Bangun aplikasi dasar secara paralel agar kegagalan STT tidak menggagalkan seluruh produk.

## Temuan prioritas tinggi

### 1. Filler akustik belum dapat dideteksi dengan aturan yang ditulis

**Rencana saat ini:** segmen voiced lebih dari 350 ms, pitch stabil, RMS stabil, dan ZCR rendah dianggap filler akustik (`eee`, `aaa`, `hmm`).

**Masalah:** ciri tersebut bukan ciri unik filler. Vokal panjang dalam kata, penekanan suara, humming, dan fonem yang memang berkelanjutan dapat memiliki karakteristik serupa. Aturan ini berisiko menghasilkan false positive dan membuat skor pengguna tidak dapat dipercaya.

**Rekomendasi:** simpan sebagai kandidat akustik eksperimental, bukan hitungan filler final. Lakukan uji precision/recall dengan rekaman berlabel. Untuk MVP, lebih aman menampilkan marker “vokal panjang/segmen voiced stabil” atau membatasi fitur ini sampai model/heuristik tervalidasi.

### 2. Fallback SPM tidak menggantikan WPM

**Rencana saat ini:** bila STT gagal, deteksi puncak envelope energi digunakan untuk menghitung suku kata per menit.

**Masalah:** satu puncak energi tidak selalu sama dengan satu suku kata. Konsonan, vokal yang menyatu, noise, jeda, dan artikulasi akan memengaruhi hitungan. SPM juga bukan WPM.

**Rekomendasi:** bila STT tidak lolos PoC, tetap keluarkan metrik DSP yang dapat dipertanggungjawabkan (jeda, level sinyal relatif, variasi pitch dengan caveat), tetapi hilangkan WPM/filler leksikal. SPM hanya boleh menjadi eksperimen terpisah setelah dievaluasi terhadap anotasi manusia. Jangan mengganti label WPM menjadi SPM tanpa mengubah ekspektasi produk.

### 3. Whisper belum tentu mempertahankan filler dan timestamp kata

**Rencana saat ini:** hasil Whisper dipakai untuk WPM, filler leksikal, transkrip, dan marker waktu.

**Masalah:** model ASR dapat menormalkan atau melewatkan disfluency. Timestamp hasil STT juga dapat berada pada level segmen, bukan setiap kata. Karena itu, deteksi frasa filler dan ketukan marker kata tidak otomatis presisi.

**Rekomendasi:** benchmark data Bahasa Indonesia spontan yang memang memuat “eee”, “anu”, “apa ya”, “kayak”, dan sebagainya. Ukur WER/CER, recall kata filler, serta resolusi timestamp. Bila diperlukan, uji forced alignment atau model yang menghasilkan word timestamps. Acceptance criteria harus menilai ini secara terpisah dari sekadar “transkrip muncul”.

### 4. Pause/Resume membuat dua definisi durasi bercampur

**Rencana saat ini:** ketika Pause, AudioRecord berhenti menulis frame; durasi dihitung dari byte PCM.

**Masalah:** byte PCM memberi durasi file yang terekam, tetapi tidak menghitung waktu pengguna berhenti sementara. Target durasi presentasi biasanya berkaitan dengan waktu latihan nyata. Sesudah Resume, waktu pada WAV juga terkompresi sehingga timestamp marker berbeda dari jam sesi.

**Rekomendasi:** simpan `recordedAudioDurationMs`, `activeSessionDurationMs`, dan (bila berguna) `wallClockDurationMs`. Rekomendasi awal: tombol Pause menghentikan timer target; WPM memakai durasi sesi aktif, termasuk jeda alami yang terekam tetapi tidak termasuk manual Pause. Articulation rate memakai `activeSpeakingDurationMs`. Simpan mapping offset hanya bila UI perlu menyelaraskan timeline WAV dengan wall-clock timeline. Konfirmasi definisi ini sebelum implementasi.

### 5. Backup default dapat bertentangan dengan klaim local-only

**Rencana saat ini:** mengecualikan `recordings/` dan `models/` dari backup.

**Masalah:** database Room menyimpan transkrip, judul materi, catatan, rating, dan metrik. Android Auto Backup secara default memasukkan hampir semua data aplikasi kecuali direktori tertentu/aturan exclude. Mengecualikan WAV saja belum memastikan data latihan tidak dikirim ke cloud backup.

**Rekomendasi:** buat keputusan eksplisit: (A) tidak membackup data latihan sama sekali, atau (B) mengizinkan backup metadata/data pilihan dengan disclosure dan aturan yang tepat. Bedakan cloud backup dari device-to-device transfer. Implementasikan kedua format rules untuk Android 11 ke bawah dan Android 12+.

### 6. Permission notifikasi terlalu diperlakukan sebagai syarat rekam

**Rencana saat ini:** `POST_NOTIFICATIONS` disebut wajib dan ditangani bersama izin mikrofon.

**Fakta platform:** Android tidak mewajibkan permission `POST_NOTIFICATIONS` untuk memulai Foreground Service. Jika ditolak, pemberitahuan FGS tidak tampil di notification drawer tetapi masih ditampilkan melalui Task Manager. Perekaman tetap membutuhkan `RECORD_AUDIO` dan izin/jenis FGS yang sesuai.

**Rekomendasi:** jangan membuat penolakan notifikasi menggagalkan sesi. Tetap sediakan notifikasi FGS, jelaskan statusnya pada UI, dan minta notification permission secara kontekstual.

### 7. Model delivery dan ukuran aplikasi belum punya dasar terukur

**Rencana saat ini:** AAB 15–20 MB dan model Whisper Tiny INT8 sekitar 40–55 MB; alternatif PAD dianggap menghilangkan kebutuhan internet permission.

**Masalah:** ukuran artefak tergantung versi AAR, ABI, model, compression, dan delivery mode. Rilis `sherpa-onnx` v2.0.3 yang tersedia 22 November 2026 mencantumkan AAR Android sekitar 50 MB. Itu bukan ukuran final aplikasi, tetapi cukup untuk menunjukkan bahwa estimasi AAB 15–20 MB belum dapat dipercaya. Jangan menyamakan penggunaan Play Asset Delivery dengan jaminan tidak ada permission internet tanpa memeriksa merged manifest dan implementasinya.

**Rekomendasi:** bandingkan install-time asset pack, on-demand/fast-follow, dan direct downloader melalui prototipe. Catat download size, installed size, first-run UX, offline behavior, retry, checksum, model license, dan update strategy.

### 8. Klaim privasi perlu mencakup database dan seluruh SDK

Klaim local-only layak menjadi diferensiasi, tetapi harus konsisten dengan backup, crash reporting, analytics, downloader, dan semua SDK. Data Safety “tidak mengumpulkan” dapat benar ketika seluruh data audio/teks hanya diproses di perangkat dan tidak dikirim off-device; keputusan ini harus dibuat setelah audit aliran data nyata, bukan berdasarkan niat arsitektur saja.

## Temuan prioritas menengah

### 9. `RMS` bukan ukuran keras suara yang didengar audiens

RMS/dBFS menggambarkan level digital pada jalur input. Mic gain, jarak ponsel, AGC, dan karakter perangkat memengaruhi hasil. Gunakan istilah “level rekaman” atau “sinyal relatif rendah”, bukan mengklaim volume suara di ruangan tanpa kalibrasi akustik.

### 10. “Monotone score” belum punya definisi yang dapat diuji

Standar deviasi pitch hanya satu indikator prosodi. Ia tidak cukup untuk menilai variasi intonasi, tekanan, ritme, atau kualitas presentasi. Formula skor 0–100 belum dijelaskan. Rekomendasi: jangan tampilkan angka skor sebelum formula dan validasi disepakati.

### 11. Filler leksikal tidak boleh dihitung hanya berdasarkan daftar kata

`jadi`, `terus`, `nah`, `gitu`, `kayak`, dan `maksud saya` dapat memiliki fungsi wacana yang sah. Ambang “lebih dari tiga kali per menit” masih asumsi. Bedakan filler eksplisit, kata penghubung kontekstual, dan frasa yang perlu konfirmasi pengguna. Buat kamus dapat diedit dan tunjukkan bukti transkrip.

### 12. “Cue card viewer” berbeda dari “teleprompter”

Issue menggambarkan kartu yang berpindah secara horizontal/manual, sedangkan teleprompter biasanya menampilkan naskah dan dapat auto-scroll. Tentukan apakah VOCA hanya menyediakan kartu poin atau benar-benar teleprompter. Jangan memasukkan kata teleprompter ke listing bila perilaku itu tidak ada.

### 13. Market analysis belum bersumber

Tabel Orai/Yoodli/Speeko/Stimuler berisi klaim bahasa, cloud, harga, dan fitur tanpa sumber atau tanggal pemeriksaan. Jadikan hipotesis sampai diverifikasi di situs/produk resmi dan diuji langsung. Jangan membuat positioning dari klaim kompetitor yang belum dibuktikan.

### 14. Backlog terlalu mengelompokkan Testing pada satu issue dan Jalur B

Unit test sebaiknya menjadi bagian acceptance criteria tiap fitur. `VOCA-13` menjadi regression, integration, edge-case, dan hardening gate. CI minimum sebaiknya hadir sejak fondasi, sedangkan release signing dan verifikasi release masuk issue berikutnya.

## Saran penyederhanaan MVP

Untuk jangka 10–12 minggu dan tim tiga orang, rancangan saat ini berisiko terlalu lebar. Aku menyarankan *vertical slice* berikut sebagai baseline yang lebih aman:

- **MVP inti:** CRUD proyek presentasi dan cue cards, perekaman stabil dengan lifecycle/FGS yang benar, playback, review sederhana, marker jeda hening, catatan timestamp manual, dan riwayat dasar.
- **Fitur bersyarat PoC:** transkrip lokal, WPM, dan kandidat filler leksikal hanya masuk MVP bila Whisper lolos uji kualitas Bahasa Indonesia, performa perangkat minimum, ukuran artefak, lisensi, dan kompatibilitas native dependency.
- **Ditunda dari MVP:** skor monoton 0–100, filler akustik otomatis sebagai hitungan final, SPM berbasis envelope energi, grafik tren lanjutan, dan fitur yang belum punya metrik validasi.

Dengan urutan ini, produk tetap dapat didemokan sebagai alat latihan presentasi dan review audio meski STT gagal. Jangan membuat fallback yang mengganti satu metrik tidak valid (WPM) dengan metrik lain yang belum tervalidasi (SPM).

## Rekomendasi urutan implementasi

1. Tetapkan target pengguna, alur utama, arti Pause, backup, dan target Play Store.
2. Bangun project shell + CI + Room + CRUD proyek/cue cards.
3. Buktikan perekaman dan playback pada perangkat fisik; uji permission, layar mati, interupsi, dan file lifecycle.
4. Buat DSP yang terukur (waveform, VAD/jeda, level sinyal) sebelum mengembangkan skor interpretatif.
5. Jalankan PoC STT dan evaluasi kualitas Bahasa Indonesia. Lanjut hanya bila metrik lulus.
6. Tambahkan review/transkrip/marker sesuai presisi timestamp yang tersedia.
7. Hardening, release, privacy/Data Safety audit, UAT, dan publikasi Google Play Production sebagai deliverable wajib. Periksa closed-testing requirement berdasarkan jenis/tanggal akun.

## Keputusan yang paling mendesak

Lihat [[06-Project-Management/02-Decision-Log]]. Jangan menganggap rencana sekarang sepenuhnya siap dieksekusi sebelum keputusan P0 ditutup.
