---
title: "Project dan Media Library"
type: architecture
status: needs-review
updated: 2026-12-18
tags: [voca, redesign, storage, media]
---

# Project dan Media Library

[[01-Product/03-Redesign-Ruang-Latihan|Peta redesign]] · [[06-Project-Management/02-Decision-Log|Decision Log]]

## Pilihan penyimpanan

**D-029 · Hybrid Storage.** Setiap project memiliki Media Library. Pengguna dapat memilih Copy atau Link untuk materi impor. Satu sumber file cukup untuk beberapa alat atau halaman di project yang sama.

| Pilihan | Keuntungan | Biaya atau risiko |
|---|---|---|
| Copy to Project | Materi tetap tersedia jika file asal dipindah, cocok untuk penggunaan offline | Mengambil ruang tambahan dan tidak otomatis mengikuti perubahan file asal |
| Link to Original File | Hemat ruang dan dapat mengikuti isi file asal | Akses bisa hilang jika file dipindah, dihapus atau izin dicabut |
| Hybrid, dipilih | Pengguna dapat menyesuaikan penyimpanan dengan ukuran dan kebutuhan | Perlu penanda sumber dan mekanisme pemulihan |

### Nilai awal yang dibahas

| Jenis | Default | Opsi pengguna |
|---|---|---|
| Teks impor, PDF, gambar | Copy | Dapat memilih Link |
| Audio dan video referensi | Link | Dapat memilih Copy |
| Rekaman asli dan hasil Studio | Penyimpanan privat aplikasi | Ekspor salinan melalui Studio |

Usulan Settings memungkinkan pengguna mengganti default untuk impor berikutnya. File tertaut dari penyedia cloud mungkin tidak tersedia saat offline. Untuk materi penting, sediakan **Make Offline Copy**.

## Tindakan dan batas penghapusan

| Aksi di Media Library | Perilaku yang diusulkan |
|---|---|
| Import | Pilih sumber dan mode penyimpanan. Tampilkan tipe serta status akses |
| Add to Canvas | Tambahkan materi ke halaman melalui tool yang sesuai |
| Show Usage | Tampilkan halaman dan alat yang memakai sumber ini |
| Replace | Ganti sumber tanpa mengubah layout. Jelaskan dampak jika sumber dipakai bersama |
| Relink | Pilih kembali file untuk memulihkan akses tanpa membuat ulang susunan |
| Make Offline Copy | Buat salinan privat dari materi tertaut yang dapat diakses |
| Remove | Lepas materi dari project. Tampilkan pemakai sebelum menghapus sumber yang masih digunakan |

Melepas tampilan dari halaman mempertahankan alat dan materi. Menghapus alat dari project tidak otomatis menghapus materi di Media Library. Melepas tautan tidak menghapus file asli milik pengguna. Kebijakan penghapusan project, salinan privat, pemulihan dan rekaman yang perlu dipertahankan masih terbuka.

**Contoh.** Lima halaman memakai satu PDF. Mengganti layout melalui Smart Replace atau menghapus satu tampilan tetap menyisakan PDF bagi empat halaman lain. Jika tautan PDF terputus, pertahankan identitas sumber dan berikan aksi Relink. Halaman dan alat lain tetap dapat digunakan.

## Dampak terhadap desain data

Dalam `core/data/local/VocaEntities.kt`, `ProjectEntity` saat ini masih memuat satu kelompok atribut referensi. Usulan model baru memisahkan identitas file dari [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi|tool dan tampilannya]]. Dua viewer independen dapat membaca file yang sama tanpa berbagi posisi. Satu Linked Tool juga dapat muncul beberapa kali tanpa menggandakan berkas.

Gunakan pemilih dokumen sistem untuk sumber yang dipilih pengguna. Untuk Link, pertimbangkan izin URI persisten jika tersedia dan periksa kembali akses saat membuka project. Lihat [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files) yang diperiksa 17 Desember 2026. Desain migrasi dari project lama, pengelolaan backup dan perilaku jika penyimpanan penuh masih perlu ditetapkan.

## Opsi portabilitas setelah v1

Format project portabel dengan ekstensi sementara `.voca` dapat memuat konfigurasi, halaman, relasi alat dan materi. Riwayat dan rekaman sebaiknya hanya disertakan atas pilihan pengguna. Tautan lokal perlu dikemas sebagai salinan atau dipulihkan di perangkat tujuan. Format, kompatibilitas versi dan batas ukuran belum diputuskan. Ekspor project berbeda dari menyimpan [[01-Product/04-Canvas-Halaman-dan-Preset|preset]].
