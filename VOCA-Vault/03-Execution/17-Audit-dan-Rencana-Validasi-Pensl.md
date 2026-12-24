---
title: Audit dan rencana validasi Pensl V2
updated: 2026-12-24
status: proposed
tags: [pensl, audit, v2]
---

# Audit dan rencana validasi Pensl V2

**Rekomendasi.** Pertahankan ruang lingkup 2.0.0. Lanjutkan validasi internal sebelum mengajukan update. Fokus pada dua janji produk. Pemula bisa memperoleh berkas yang benar tanpa memahami graf. Pengguna berpengalaman bisa mengubah graf, mendengar perbedaannya dan melanjutkan dari revisi yang sama.

## Perubahan sejak audit awal

Branch lokal v2/audio-editor bersih sebelum audit, 15 commit di depan referensi origin lokal. Rentang f2bd305..928c974 mencakup lima commit dan 79 berkas. Commit terakhir hanya memperbarui tujuh dokumen vault sehingga kode aplikasi tetap setara 053c75b. Pemeriksaan git diff --check pada rentang tersebut bersih.

- b27b996 menangani A1–A5 dan B1–B5 dari [[06-Project-Management/04-Audit-Pensl-V2-24-Des]]. Jadikan reproduksi lama skenario regresi. Belum ada reproduksi ulang independen di perangkat dalam audit ini.
- 9426e8f menambah pengujian cabang Pendar dan lisensi. 3ab51fb dan 053c75b menyatukan tema, font, ikon dan maskot. Karena visual berubah sesudah perbaikan layout, prioritaskan pengukuran ulang pada tinggi sempit, font besar dan graf paralel.
- [[03-Execution/16-Rencana-Stabilisasi-Pensl-V2]] mencatat 15 butir selesai dan 19 terbuka. Beberapa butir mencampur pekerjaan selesai dan pengujian lanjutan. Keterangan bahwa sisanya memerlukan HP, uji dengar atau listing melewatkan otomasi yang bisa langsung dikerjakan.
- Bukti terdahulu di catatan kandidat mencakup 17 tes instrumentasi berjalan dan dua dilewati, alignment 16 KB serta sanitizer pada revisi engine sebelumnya. Catat nama dan alasan setiap skip pada putaran berikutnya. README root masih menampilkan VOCA dan logo lama. Pertahankan konteks versi publik sambil membedakan dokumentasi kandidat.

## Temuan baru dan urutan kerja

### 1. Tutup celah antara editor dan file akhir

EditorJourneyTest.kt sudah memeriksa Daftar setelah Activity dibuat ulang, perubahan Shimmer, A/B, undo/redo dan pembatalan preview. Pemeriksaan ekspor berakhir di assertIsEnabled. ExportSection.kt sudah menangkap snapshot melalui PendingExport.Saver. Risiko yang tersisa adalah revisi yang benar-benar dirender setelah kembali dari pemilih tujuan.

- [ ] Tambahkan perjalanan terpisah untuk contoh → Canvas, impor pertama → Ringkas dan project tersimpan → mode terakhir pada paket .v2test. Gunakan data uji terisolasi dan periksa ulang nilai setelah buka ulang.
- [ ] Ekspor WAV dari revisi A ke tujuan uji. Ubah dokumen ke B selama pemilih aktif, buat ulang Activity dan ulangi dengan proses mati. Decode file dan bandingkan jumlah frame serta sampel dengan render A yang memakai pengaturan mastering identik. Pastikan kontrol negatif B berbeda. Uji batal, ruang habis dan tujuan ditolak tanpa kehilangan project.
- [ ] Di .github/workflows/android-ci.yml tambahkan pekerjaan emulator untuk tes singkat. Workflow sekarang membangun APK dan menjalankan tes host tanpa menjalankan perjalanan Android. Gagalkan pekerjaan bila perjalanan wajib dilewati. Arsipkan XML dan screenshot kegagalan dengan data sintetis saja.

### 2. Pastikan pengukuran performa bisa dipercaya

PresetPlaybackTest.kt mencatat statistik tiap interval hingga 60 detik tetapi hanya membandingkan callbacks akhir dengan awal. Urutan 100 → 200 → 200 masih memenuhi syarat kemajuan total bila metrik lain lolos. Ini kelemahan deteksi, belum ada bukti audio berhenti pada perangkat.

- [ ] Buat tes evaluator statistik untuk penghitung naik, macet dan reset. Periksa kemajuan setiap interval penuh, validitas sample rate dan ukuran burst. Simpan interval gagal. Hindari membandingkan dua pembacaan tanpa jeda pada akhir loop.
- [ ] Lakukan uji singkat terisolasi lalu jalankan tujuh preset masing-masing 600 detik pada HP sesuai D-084 di [[06-Project-Management/02-Decision-Log]]. Setelah pemanasan satu detik, xrun dan underrun harus tetap, rata-rata callback di bawah 70% anggaran. Catat perangkat, rute, versi dan hasil per preset. Pisahkan uji beban interaktif Pendar dari uji loop statis.

### 3. Buktikan keandalan dan keterbacaan

- [ ] Ulangi migrasi skema 1–4, Pendar lama tipe 35, duplikat sumber, WAV hilang, draf putus dan model NR hilang. Periksa pemulihan di Ringkas dan Daftar, kesesuaian audio, serta kemampuan membuka ulang setelah pembatalan pembersihan.
- [ ] Otomasikan batas 479/480 dp tinggi dan 639/640 dp lebar setelah inset. Ambil bukti HP dan tablet dua orientasi, split-screen, ID/EN, dua tema dan font 1×/2×. Pastikan Putar, A/B dan pemulihan NR terjangkau, nilai parameter terbaca dan rotasi menjaga posisi serta pilihan node. Ulangi di Rekam dan Converter dengan keyboard terbuka.
- [ ] Periksa TalkBack, fokus audio, headphone terlepas dan seek di ujung ekor efek pada perangkat. Catat langkah, hasil dan revisi untuk setiap kegagalan.

### 4. Keputusan produk dan syarat rilis

- [ ] Pertahankan jalur contoh sebagai demonstrasi Canvas. Ambil pelajaran dari [[07-Eksplorasi/01-Ide-Rekam-dan-Olah-Audio-Efek-Canvas-Node-dan-Tema-Pensil]] dengan menguji apakah pengguna bisa menghubungkan satu perubahan Shimmer dengan hasil dengar. Perbandingan Purpl masih konseptual.
- [ ] CreativePresets.kt masih menyetel mix Pitch dan Saturation ke nol serta EQ netral. Bandingkan Pendar saat ini dengan varian berwarna pada sumber dan loudness setara. Jika pengguna kesulitan membedakan efek, uji penjelasan kontrol sebelum menambah node. Pertahankan suara project lama.
- [ ] Menjelang rilis, ukur keberhasilan pemula merekam sampai ekspor tanpa bantuan dan pengguna mahir memakai ulang preset pada sumber lain. Tunda fitur baru dan penanganan engsel khusus selama validasi.
- [ ] Ikuti [[05-Release/01-Checklist-Rilis-Play-Store]]. Cocokkan ID, kode versi, signing, privasi, lisensi, identitas dan materi listing dengan kandidat. Setelah persetujuan track, buktikan update V1 berisi data dan instalasi bersih. Tahan produksi bila ada kehilangan data, ketidaksesuaian ekspor, gangguan audio atau tugas utama terblokir. Publikasi memerlukan keputusan tersendiri.

## Verifikasi lokal audit ini

Gradle offline dengan -PisolatedTest berhasil menjalankan rangkaian :app:testDebugUnitTest :engine:testDebugUnitTest :dsp:test :app:lintDebug :app:assembleRelease. Sebanyak 37 tugas dijalankan dan 131 sudah mutakhir. XML mencatat 333 tes app, 66 engine dan 69 DSP tanpa gagal, error atau skip. Lint debug mencatat 0 error dan 29 peringatan. Instrumentasi, sanitizer, pengukuran HP dan uji dengar tidak diulang.
