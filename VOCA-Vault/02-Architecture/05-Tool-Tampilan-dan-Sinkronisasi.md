---
title: "Tool, tampilan dan sinkronisasi"
type: architecture
status: needs-review
updated: 2026-12-18
tags: [voca, redesign, tools, sync]
---

# Tool, tampilan dan sinkronisasi

[[01-Product/03-Redesign-Ruang-Latihan|Peta redesign]] · [[06-Project-Management/02-Decision-Log|Decision Log]]

## Satu alat dengan beberapa tampilan

**D-022 dan D-023.** Project memiliki alat. Halaman menampilkan alat melalui Tool View. Satu timer yang ditampilkan pada tiga halaman mempunyai satu hitungan, satu status dan satu alarm. Saat timer dijeda dari halaman Naskah, halaman Presentasi juga menunjukkan waktu yang sama.

| Konsep | Tanggung jawab yang diusulkan |
|---|---|
| Project | Menyimpan halaman, koleksi tool, relasi dan sumber materi |
| Page | Menyimpan nama, urutan, layout dan tampilan alat |
| Tool | Identitas stabil, jenis, konfigurasi, perilaku dan status bersama |
| Tool View | Referensi ke tool, halaman, posisi, ukuran dan pengaturan lokal |
| Media | Sumber file yang dapat dipakai beberapa alat independen |
| Session | Mengatur aktivitas latihan, waktu dan hubungan dengan rekaman |

**Contoh.** T01 timer, T02 PDF, T03 naskah, T04 catatan dan T05 audio meter menghasilkan lima alat dengan tujuh tampilan.

| Halaman | Tampilan | Bentuk T01 |
|---|---|---|
| Presentasi | T01, T02, T04 | Kecil di kanan atas |
| Naskah | T01, T03 | Melebar di atas |
| Monitoring | T01, T05 | Besar di tengah |

### Pilihan tampilan lintas halaman

- **Linked Tool, dipilih.** Pengguna memilih alat yang sudah ada di project. Setiap halaman bebas menentukan ukuran dan posisi. Tindakan *Tampilkan di semua halaman* dapat membuat tampilan sekaligus. Penanganan halaman penuh dan halaman baru masih perlu dipilih.
- **Pin to all pages.** Posisi permanen mudah ditemukan, tetapi mengambil ruang di semua halaman. Pertimbangkan setelah aturan benturan layout jelas.
- **Global Toolbar.** Cocok untuk status dan kontrol rekam yang selalu perlu dijangkau. Ruangnya terbatas untuk alat besar.
- **Master Layout.** Kandidat untuk mengatur elemen umum banyak halaman dari satu tempat.

Usulan menu **Tambah Alat** menawarkan alat baru atau alat dalam project. *Duplicate* membuat alat independen, *Link* memakai alat yang sama, *Unlink* membuat salinan independen untuk tampilan tersebut, dan *Move* memindahkan tampilan. *Remove from page* hanya melepas tampilan. *Delete from project* perlu menunjukkan halaman terdampak dan meminta konfirmasi. Sumber file mengikuti [[02-Architecture/06-Project-dan-Media-Library|aturan Media Library]].

## Configurable Sync

Full Sync selalu mengikuti posisi yang sama. Independent View memudahkan membuka dua bagian dokumen sekaligus. **Configurable Sync** memungkinkan pengguna memilih atribut yang mengikuti sumber bersama. Misalnya satu halaman mengikuti slide ke-5 sedangkan halaman referensi tetap membuka lampiran ke-20. Saat navigasi PDF independen, perubahan halaman di lampiran juga tidak menggerakkan slide utama.

Nilai awal berikut masih **usulan**. Letak dan ukuran tampilan selalu milik halaman. Pilihan lanjutan cukup muncul jika relevan.

| Tool | Bersama secara default | Lokal per tampilan |
|---|---|---|
| Timer | Target, waktu tersisa, alarm, status | Format angka dan visibilitas kontrol |
| Stopwatch | Waktu, status dan lap | Bentuk kontrol |
| PDF | File dan halaman aktif | Zoom dan posisi dalam halaman |
| Text | Isi naskah | Ukuran font dan scroll |
| Teleprompter | Naskah, posisi baca, kecepatan | Font, margin dan tampilan |
| Image | File | Zoom dan posisi |
| Audio | File, playback dan volume | Kontrol yang ditampilkan |
| Video | File, playback dan volume | Ukuran dan tampilan |
| Waveform dan meter | Sumber audio | Skala dan gaya visual |

Untuk dua hitungan yang berbeda, buat dua timer independen. Menampilkan sumber audio yang sama beberapa kali tidak perlu menggandakan player. Dua tool PDF dapat menggunakan satu file walaupun navigasinya terpisah.

### Saat halaman tidak terlihat

Usulan perilaku saat tampilan terakhir hilang dari layar adalah mempertahankan timer, stopwatch, rekaman dan audio yang aktif. Simpan posisi PDF, gambar dan teks. Jeda video dan teleprompter secara default dengan opsi untuk melanjutkan. Hentikan rendering meter dan waveform yang tersembunyi tanpa menghentikan sumber audio. Jika tampilan terkait masih terlihat di halaman tujuan, hindari jeda selama transisi.

## Pemisahan sistem yang diusulkan

- Project Manager dan Storage menangani penyimpanan, autosave, pemulihan dan versi format project.
- Tool Registry mendeskripsikan jenis, ukuran minimum dan kemampuan alat. Setiap instance memiliki identitas stabil saat disimpan dan dibuka kembali.
- Layout Engine mengelola koordinat grid. Split kelak dapat menyimpan pohon pembagian dan rasio. Freeform memerlukan koordinat, zoom dan urutan layer. Adaptive membutuhkan prioritas dan batas ukuran. Cukup bangun Grid dahulu.
- Session Controller, Media Manager dan Recording Engine mengelola waktu serta resource selama latihan. Menghapus tampilan tidak dengan sendirinya mengakhiri sesi.
- Integration Engine menjadi kandidat setelah kebutuhan otomatisasi jelas. Rancangan ini belum menetapkan skema Room, migrasi maupun API Kotlin.

## Integrasi antaralat

Linked Tool menampilkan alat yang sama. Integrasi menghubungkan kejadian pada satu alat dengan aksi alat lain. Usulan tahapannya mulai dari aturan bawaan, lalu editor **Ketika → Lakukan**, kemudian Connection Mode dengan node editor jika jumlah hubungan membutuhkannya.

| Sumber | Contoh kejadian | Aksi yang dapat dituju |
|---|---|---|
| Sesi | Latihan dimulai | Mulai timer, jalankan scroll setelah hitung mundur |
| Timer | Peringatan, waktu habis | Tampilkan peringatan, pindah canvas atau hentikan rekaman sesuai aturan |
| PDF | Halaman berubah | Tandai waktu per slide |
| Audio atau video | Play, posisi tertentu, selesai | Gulir lirik, mulai atau akhiri take sesuai pilihan |
| Recorder | Mulai, jeda, berhenti | Ikuti waktu rekam atau hentikan scroll |
| Voice command | Perintah dikenali | Bedakan “slide berikutnya” dan “canvas berikutnya” |

Klasifikasikan kemampuan tiap fungsi. Jam bisa berdiri sendiri, timer bisa menerima koneksi opsional, penanda kata terucap membutuhkan sumber ucapan, sedangkan gambar statis tidak menerima perintah pause audio. Dalam Connection Mode, tampilkan input dan output kompatibel, arah hubungan, sumber yang hilang dan kesalahan. Gunakan ikon serta keterangan bersama warna. Cegah siklus pemicu dan sembunyikan detail koneksi selama latihan. Tampilan node dan daftar aturan dapat memakai model yang sama.

## Yang masuk v1 (issue #2)

Workspace v1 sengaja lebih kecil dari rancangan di atas. Yang dikerjakan:

- Grid per halaman dengan 2 kolom di portrait dan 4 di landscape. Ukuran alat S, M, L, dan Penuh diatur dari menu alat, urutan dipindah lewat menu (tanpa drag bebas). Aturan ukuran dan penempatan ada di `CanvasGridLayout` dan diuji sebagai fungsi murni.
- Alat: Timer (hitung mundur dan stopwatch), Text (gulir manual, ukuran font), PDF, Gambar, Audio, dan Monitoring (level meter dari `RecordingSessionController`).
- Linked Timer: tampilan Timer bisa mengikuti Timer lain di halaman yang sama. Satu state dan satu alarm dipakai bersama. Tidak ada rantai: sumber tidak boleh ikut menaut. Alarm berupa getaran haptic dan tanda merah di layar, bukan suara, supaya tidak terekam mikrofon.
- Layout Lock mengunci ukuran, urutan, tambah, dan hapus alat; isi alat tetap bisa diubah. Practice Mode menyembunyikan toolbar dan menu editor, dan menjaga layar tetap menyala.
- Session ke Take: sesi dibuat saat aktivitas pertama (timer jalan atau mulai merekam). Pause dan Resume melanjutkan take yang sama, Stop menutup take, Start berikutnya membuat take baru. Perekaman tidak pernah mulai otomatis.

Ditunda ke v1.1: drag dan resize bebas, Configurable Sync (termasuk rekam otomatis saat timer jalan), Smart Replace, Link dan Relink media, Undo dan Redo, Focus Mode, teleprompter otomatis, dan video.
