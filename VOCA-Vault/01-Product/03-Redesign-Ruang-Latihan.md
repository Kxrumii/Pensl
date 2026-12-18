---
title: "Redesign VOCA — Ruang latihan modular"
type: product-design
status: needs-review
updated: 2026-12-18
tags: [voca, product, redesign, canvas]
---

# VOCA sebagai ruang latihan modular

[[README|Beranda]] · [[06-Project-Management/02-Decision-Log|Keputusan]] · [[03-Execution/05-Rilis-Bertahap-dan-Validasi|Rilis dan validasi]]

VOCA membantu pengguna menyusun ruang latihan berbicara di layar HP. Pengguna memilih alat, menata materi, lalu berlatih dengan atau tanpa rekaman. Satu project dapat dipakai berulang kali untuk membandingkan hasil latihan.

> [!important] Hasil diskusi 17 Desember 2026
> Versi pertama memakai **Grid Canvas multipage** dan **Record Studio terpisah**. Dalam jangka panjang, Studio menjadi workspace khusus yang dapat diatur dengan sistem canvas yang sama. Keputusan desain tercatat di D-018 sampai D-030. Detail interaksi dan contoh di bawah masih dapat berubah setelah diuji.

## Peta rancangan

- [[01-Product/04-Canvas-Halaman-dan-Preset|Canvas, halaman dan preset]] membahas cara menata layar, mengunci layout, serta mengganti preset tanpa kehilangan materi.
- [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi|Tool dan tampilan]] menjelaskan satu timer di banyak halaman, sinkronisasi PDF dan pengembangan integrasi.
- [[01-Product/05-Sesi-Rekaman-dan-Studio|Sesi, rekaman dan Studio]] membahas kontrol latihan, beberapa take, riwayat dan penggunaan kembali perekam.
- [[02-Architecture/06-Project-dan-Media-Library|Project dan Media Library]] membahas sumber file, penyimpanan, penghapusan dan pemulihan tautan.
- [[03-Execution/05-Rilis-Bertahap-dan-Validasi|Batas v1 dan rencana pengujian]] memuat tenggat v1, risiko dan pertanyaan lanjutan.
- [[99-References/02-Referensi-Desain-Canvas|Referensi desain]] mencatat pola yang dipelajari dari aplikasi lain.

## Contoh penggunaan

| Aktivitas | Susunan yang berguna | Yang ingin diketahui atau dilatih |
|---|---|---|
| Presentasi | PDF, catatan, timer 10 menit | Apakah penyampaian selesai sesuai target? |
| Pidato atau membaca | Naskah, teleprompter, stopwatch | Apakah tempo baca nyaman? |
| Menyanyi | Lirik, audio pengiring, rekaman | Ulang bagian tertentu dan dengarkan hasilnya |
| Voice acting | Dialog, gambar karakter, rekaman | Bandingkan beberapa interpretasi dialog |
| Dubbing atau voice-over | Video, naskah, penanda waktu | Cocokkan dialog dengan adegan |
| Podcast atau wawancara | Poin pembahasan, pertanyaan, stopwatch | Atur durasi tiap bagian |

Aktivitas di atas memakai kombinasi alat yang sama. Dukungan video, pengenalan suara dan fitur audio lanjutan masih berupa arah pengembangan.

## Masuk ke aplikasi

**D-019 · Hybrid Home.** Pada kunjungan pertama, Home menawarkan canvas kosong, preset dan rekam cepat. Tombol tambah alat di canvas kosong memberi jalan langsung untuk mulai. Jika ada project terakhir, aplikasi dapat membuka kembali workspace tersebut. Home tetap dapat dijangkau untuk berpindah project, melihat riwayat atau membuka Studio.

| Alternatif | Keuntungan | Konsekuensi |
|---|---|---|
| Canvas First | Cepat untuk latihan berulang | Pengguna baru harus menemukan sendiri alat dan preset |
| Project Manager First | Project dan fitur mudah ditemukan | Ada langkah tambahan setiap kali berlatih |
| Hybrid Home, dipilih | Akses cepat sekaligus ruang untuk menjelajah | Perlu aturan yang jelas untuk membuka kembali project |

Usulan untuk Home mencakup project terbaru, preset bawaan dan pribadi, riwayat, Quick Record, Studio serta akses pengelolaan model. Usulan untuk Settings mencakup pilihan halaman awal. Saat membuka kembali project, pulihkan susunan dan materi. Merekam, menjalankan timer atau memutar audio kembali memerlukan tindakan pengguna.

## Contoh satu alur dari awal hingga evaluasi

1. Buat project **Presentasi Sidang** dari preset Presentation di Home. Impor PDF dan tambahkan catatan.
2. Atur target 10 menit. Buat halaman Naskah yang menampilkan timer yang sama dalam ukuran kecil.
3. Terapkan preset pada halaman Naskah melalui canvas. Pertahankan isi yang cocok dengan Smart Replace.
4. Kunci susunan atau masuk Practice Mode. Mulai sesi dan pilih sendiri apakah akan merekam.
5. Berpindah halaman sambil berbicara. Timer tetap berjalan. Jika latihan melewati target, usulan tampilan menunjukkan kelebihan waktu.
6. Hentikan rekaman lalu rekam ulang satu bagian dalam sesi yang sama. Buka salah satu take di Studio. Sesi berikutnya dapat dilakukan tanpa rekaman.

## Katalog alat yang dibahas

Daftar ini menjelaskan arah tiap alat. Penentuan prioritas ada di [[03-Execution/05-Rilis-Bertahap-dan-Validasi|rencana rilis]].

| Alat | Perilaku yang diusulkan | Pengembangan lanjutan |
|---|---|---|
| Time | Countdown dan stopwatch dalam satu alat. Start, pause, resume, reset, lap, peringatan visual dan bunyi | Overtime setelah nol, batas peringatan yang bisa diatur, durasi per slide. Fokus awal ketika aplikasi terbuka |
| Text | Tulis, tempel, edit, gulir manual, ukuran font, jarak baris, perataan, warna dan latar | Mode Notes, Script dan Teleprompter. Auto-scroll, kecepatan, hitung mundur, penanda baris, mirror dan pelacakan kata |
| PDF | Pilih halaman, maju/mundur, fit, zoom dan nomor halaman | Preview slide berikutnya dan kontrol suara |
| Image | Tampilkan gambar, pan, zoom dan fit | Crop, rotasi dan navigasi kumpulan gambar |
| Audio | Play, pause, seek, volume dan kecepatan | Loop A–B, bookmark, waveform dan pitch. Contoh mengulang chorus detik 45–75 |
| Video | Playback, seek, kecepatan dan mute audio asli | Loop, navigasi frame, penanda dialog dan sinkronisasi take |
| Monitoring | Tampilkan durasi, level atau waveform dari perekam bersama | Indikator clipping dan pilihan tampilan Studio |

**Import File.** Usulan satu pintu impor mengarahkan TXT ke Text, PDF ke viewer, JPG/PNG/WebP ke Image, MP3/WAV/M4A ke Audio serta MP4/WebM ke Video sesuai dukungan aktual. Saat ini `ui/practice/ReferenceViewer.kt` sudah memiliki jalur PDF, gambar dan audio Media3. Video masih menampilkan pemberitahuan belum didukung. Daftar ekstensi ini belum menjadi janji kompatibilitas.

**PPT dan dokumen.** Usulan awal adalah ekspor presentasi ke PDF untuk mempertahankan tampilan statis dengan konsekuensi kehilangan animasi dan interaksi. Rendering PPTX lokal perlu pengujian font dan layout. Konversi server memerlukan jaringan, biaya dan keputusan privasi. Membuka aplikasi eksternal memutus konteks canvas. Dukungan langsung PPT/PPTX, DOCX dan format lain masih terbuka.

### Tiga kebutuhan suara yang berbeda

1. **Voice Command** menjalankan perintah pendek. Uji kata “next” dalam kalimat biasa agar tidak memindahkan slide tanpa sengaja. Pertimbangkan “VOCA, lanjut”, frasa kustom, aktivasi sementara, tombol manual dan remote Bluetooth.
2. **Speech Tracking** mengikuti baris atau kata yang diucapkan. Perlu menangani jeda, pengulangan, improvisasi, koreksi dan lompatan paragraf sebelum menggerakkan naskah otomatis.
3. **Speech Analysis** mengevaluasi tempo, jeda, volume dan perubahan antarrekaman. **Tidak masuk v1** (D-004 sampai D-007). Bila dikerjakan, validasi per aktivitas dan bahasa sebelum menampilkan skor. Kriteria presentasi tidak langsung berlaku untuk menyanyi atau akting.

## Batas pembahasan

Presentasi tetap menjadi contoh utama untuk menguji alur dari awal sampai akhir. Prioritas persona dan metrik suara masih terbuka. Identitas visual sudah ditetapkan di D-051. Batas fitur v1 ada di [[01-Product/02-Scope-v1|Scope v1]] dan [[01-Product/01-Visi-Produk-dan-Diferensiasi|visi produk]].
