---
title: "Audit Pensl V2 pada 24 Desember 2026"
type: audit
status: needs-review
updated: 2026-12-24
tags: [voca, pensl, v2, audit, ux, audio]
---

# Audit Pensl V2 pada 24 Desember 2026

[[03-Execution/16-Rencana-Stabilisasi-Pensl-V2|Rencana tindak lanjut]] · [[06-Project-Management/02-Decision-Log|Keputusan produk]] · [[03-Execution/15-Desain-UX-Fase-2|Desain UX]]

**Kesimpulan.** Pensl sudah bisa dipakai untuk mencoba alur impor, preset, dan perakitan graf. Rekomendasi saat ini adalah menguji secara internal dengan data contoh dan menahan kandidat rilis. Ada bukti project preview lama tidak bisa dibuka, informasi durasi yang tertinggal setelah edit, dan satu tes perjalanan editor yang gagal. Pemulihan NR di Mode Ringkas juga berisiko mengunci pengguna.

## Yang berubah sejak acuan awal

Audit mencakup branch `v2/audio-editor`, 10 commit dari `00e8f91` sampai `f2bd305`, 168 berkas berbeda. Awalnya tidak ada perubahan staged, unstaged atau berkas baru. Angka 10 mengacu pada pembanding Git lokal `origin/v2/audio-editor`. Tidak ada fetch atau publikasi.

| Area | Kondisi yang ditemukan | Implikasi |
|---|---|---|
| Identitas | D-091 dan resource terbaru memakai Pensl, tema kertas/grafit dan papan/kapur, maskot ber-headphone. | Gunakan Pensl untuk menyebut build ini. Nama repo masih VOCA. Konfirmasi materi publik sebelum rilis karena arahan awal pernah mempertahankan nama VOCA sementara. |
| Alur | D-090 dan desain 15 membedakan Rekam, Impor/Share dan Converter. Rekam membuka Ringkas, impor mengikuti mode terakhir dengan bawaan Ringkas, contoh membuka Canvas Pendar, project lama mengingat mode. | Aturan awal Canvas untuk semua audio sudah berbeda. Pertahankan akses satu ketuk ke Canvas dan jadikan klip contoh jalur belajar. |
| Dokumen | Room 5 menyimpan revisi, graf, preset, status mode dan NR. Canvas dan Daftar menampilkan proyeksi NR setelah Sumber. Proses NR sendiri tetap offline sebelum DSP real-time. | Pendekatan ini memungkinkan satu project untuk dua tingkat keahlian. Riwayat, gelombang, draf dan ekspor harus mengacu ke revisi yang benar. |
| Pendar | D-089 mengganti node tunggal 35 dengan 11 node termasuk Sumber dan Keluaran, 13 kabel, tiga Mix. | Rangkaian bisa dipelajari pengguna, tetapi biaya membaca graf dan kompatibilitas meningkat. Bukti performa node lama tidak meluluskan graf ini. |
| Distribusi | D-092 mempertahankan `app.project.kel2`. Gradle memakai 2.0.0, kode 2, target 36, arm64-v8a dan x86_64. | Kompatibilitas update di Play, signing dan kode tertinggi belum terbukti. Repo turunan dan akun pribadi tetap sesudah 2.0.0. |

Rujukan implementasi utama berada di `app/src/main/java/id/voca/audio/` dan `engine/src/main/kotlin/id/voca/engine/`. Nomor baris berikut mengacu ke `f2bd305`.

## Bukti langsung

Uji UI memakai AVD Pixel_10a read-only, paket `app.project.kel2.v2test`, tema terang, bahasa Inggris. AVD sudah memiliki project After Rain lama. Pengujian memakai sampel bawaan, tanpa membuka data HP pribadi. Perubahan ukuran merupakan simulasi jendela pada satu emulator. Tidak ada penilaian kualitas suara dengan telinga.

| ID | Langkah dan hasil | Dampak dan lokasi |
|---|---|---|
| A1 | Buka After Rain lama. Editor menampilkan pesan berkas mungkin hilang/rusak. SQLite skema 5 menyimpan urutan tipe 0, 35, 19, 1. Impor ulang FLAC yang sama berhasil. Kedua salinan cocok byte demi byte dengan sampel 281.868 byte. | **P1** Project Pendar preview lama tak terbaca. Decoder memerlukan tipe aktif. `core/project/ProjectDocument.kt:166–184`, `ui/project/ProjectViewModel.kt:480–492`, `core/audio/export/ExportPlanner.kt:33–35`. Ini kasus format dokumen di dalam skema 5. Migrasi database V1 punya jalur terpisah. |
| A2 | Impor sampel, pilih Glow/Pendar, buka Canvas, pilih Shimmer. Ubah Decay 8 s ke 0,5 s. Setelah beberapa detik Hasil masih 0:23. Kembali ke Beranda lalu buka project yang sama, durasi menjadi 0:10. | **P1** Pengguna tidak dapat mengandalkan durasi setelah edit. Jalur cepat `finishGesture` di `ProjectViewModel.kt:205–214` melewati penjadwalan di baris 174 dan 549–559. Gejala ini belum membuktikan file ekspor salah. |
| A3 | Pada 1080×2424, Ringkas memperlihatkan putar, NR, preset, Canvas dan ekspor. Pada 2016×952, gelombang dan waktu mengambil hampir seluruh tinggi. Hanya bagian atas tombol putar terlihat sebelum scroll. | **P1 UX** Membandingkan suara di HP landscape merepotkan. `SimpleProjectWorkspace.kt:77–96` memakai satu kolom bergulir dan gelombang tetap 128 dp. |
| A4 | Pendar pada Canvas memakai zoom otomatis 41% di HP portrait, 21% di HP landscape, 34% di tablet landscape 3200×2000, 60% di tablet portrait 2000×3200. Nama Shimmer dan Saturation terpotong di HP landscape. Pada tablet tersisa ruang kosong besar di sisi jalur utama. | **P2** Ikhtisar berguna, tetapi graf paralel terlihat seperti satu rantai panjang. Periksa `ui/project/editor/GraphLayout.kt` dan `GraphCanvas.kt`. |
| A5 | Instrumentasi berhenti menunggu teks Canvas terpilih selama 15 detik di `EditorJourneyTest.kt:41`. UI baru memakai ikon pindah mode dan menu untuk Daftar serta preset. | **P1 verifikasi** Sisa langkah tes ini tidak dijalankan. Tidak ada bukti dari kegagalan ini bahwa editor crash. |

## Risiko dari review kode

Temuan berikut masih memerlukan reproduksi terkontrol. Review kedua memeriksa alur produk dan mesin secara terpisah.

| ID | Risiko | Bukti dan skenario |
|---|---|---|
| B1 | **P1** Pemulihan NR tidak tersedia di Ringkas | `ProjectViewModel.kt:496–508`, `ProjectScreen.kt:114–116,374–387`, `SimpleProjectWorkspace.kt:75,188–192`, `editor/EditorWorkspace.kt:114–119`. Buka ulang project Ringkas setelah model dihapus. Status unresolved menonaktifkan switch dan pindah mode. Coba lagi, ganti dan matikan hanya ada di editor graf. |
| B2 | **P1** NR draf dapat berbeda dari suara yang dipulihkan | `ProjectViewModel.kt:128–135,159–164,365–391,480–508`. Putus kabel, ubah NR pada sumber mono, tutup lalu buka. Dokumen menyimpan graf valid dan draf, tetapi kolom NR diambil dari draf. Loader mencari model di graf valid. Uji kedua arah perubahan. |
| B3 | **P1** Kabel terkunci masih menawarkan aksi menyesatkan | `editor/EditorWorkspace.kt:41–43,73–99,230–249`, `GraphList.kt:124–127`, `GraphCanvas.kt:647–653`. Pada Sumber → NR, Sisipkan bisa kehilangan target sehingga membuat node lepas dan memblokir ekspor. Putuskan bisa menghapus NR. |
| B4 | **P1 UX** Pratinjau kehilangan pemutar | `ProjectScreen.kt:265–276`, `editor/EditorWorkspace.kt:69,134–155`. Ciutkan pemutar saat jeda, lalu coba preset pada graf kustom. Saat edit dikunci, pemutar mengambang dapat ikut hilang. |
| B5 | **P2** Kontrol NR sulit dibedakan tanpa melihat | Switch Ringkas dan slider panel NR berada terpisah dari teks judul. Periksa semantics di `SimpleProjectWorkspace.kt:168–192` dan `editor/EditorWorkspace.kt:304–323` dengan TalkBack. |

Satu dugaan awal tentang cache ekspor tidak dimasukkan sebagai bug. `di/AppContainer.kt:171–179` memegang sumber selama pipeline dan `AudioLeases` melindungi cache turunannya. Tetap uji pembersihan cache bersamaan dengan ekspor dari jalur aplikasi yang sesungguhnya.

## Nilai produk dan pelajaran dari Purpl

Mengikuti [[07-Eksplorasi/01-Ide-Rekam-dan-Olah-Audio-Efek-Canvas-Node-dan-Tema-Pensil|catatan eksplorasi]] dan [[02-Architecture/09-Riset-Referensi-Sistem-Serupa|riset referensi]], kekuatan yang layak diadaptasi adalah hubungan yang mudah dipahami antara satu perubahan kontrol dan hasil dengar. Perbandingan ini memakai catatan lokal dan graf Pensl. Belum ada uji dengar berdampingan dengan plugin Purpl.

- **Pemula.** Beranda memisahkan kebutuhan rekam, impor, dan konversi. Ringkas memberi jalan pendek ke hasil. Titik lemah saat ini adalah pemulihan saat model hilang dan posisi kontrol saat layar pendek.
- **Pengguna berpengalaman.** D-089 menampilkan jalur dry dan wet, tiga Mix serta Shimmer yang bisa dipelajari. Pada layar sempit, sediakan fokus per cabang dan konteks slot. Biarkan Daftar menjadi jalur edit setara.
- **Karakter suara.** Di `CreativePresets.kt:10–29` Pitch disetel +7 semitone tetapi mix 0, Saturation mix 0, ketiga gain EQ3 0 dB. Ini bisa menjadi titik awal eksplorasi yang disengaja. Hindari menjanjikan kontribusi harmoni, saturasi dan pembentukan tone bawaan sampai ada bukti render dan uji dengar. Uji A/B level setara sebelum memilih setelan.
- **Identitas.** Pertahankan tema Pensl dan maskot sebagai petunjuk konteks. Utamakan angka, satuan, keterbacaan kabel dan fokus. Tunda perluasan maskot, makro subgraf, kabel umpan balik dan penanganan engsel khusus.

## Hasil pemeriksaan pada checkout ini

| Pemeriksaan | Hasil |
|---|---|
| Gradle offline, varian debug terisolasi dan release lokal | Build APK debug, APK tes, APK release dan AAR engine berhasil. Tidak ada publikasi. |
| JVM | 462 lulus, terdiri dari app 327, engine 66, DSP 69. Tidak ada gagal, error atau skip dalam XML. Gradle dapat menggunakan tugas yang sudah mutakhir. |
| C++ host | CMake Release dengan Ninja di direktori baru. `engine_tests` 301 lulus, 0 gagal. ASan/UBSan dan TSan belum diulang pada audit ini. |
| Android lint debug | 0 error, 53 peringatan, termasuk 20 resource tidak terpakai, 6 kandidat plural dan 5 peringatan perhitungan ruang. |
| Instrumentasi emulator | Runner mencatat 19 tes, 1 gagal pada A5. Tujuh tes migrasi lolos. `PresetPlaybackTest` kembali lebih awal tanpa `presetSeconds`, jadi hitungan ini tidak membuktikan uji durasi. |
| Manifest dan alignment | Audit manifest release dan pemeriksaan sherpa 16 KB lulus. Pemeriksaan engine lulus untuk 8 pustaka di AAR dan 22 di APK release. |
| Git | `git diff --check 00e8f91..HEAD` bersih. Indeks kosong. |

## Hal yang masih perlu dibuktikan

Belum ada bukti pada kandidat ini untuk update Play dengan data asli, stabilitas 600 detik tiap preset pada perangkat fisik, kualitas dengar, TalkBack menyeluruh, skala font 2×, bahasa Indonesia dan tema gelap pada seluruh layar, gangguan storage dan proses mati sepanjang ekspor. Pengujian yang membutuhkan pemilik produk tetap dijadwalkan menjelang rilis.

[[00-Home/01-Status-Proyek]] dan README publik masih menonjolkan V1. [[03-Execution/06-Roadmap-V2]] mencatat fase 1–3 sebagai langkah berikutnya padahal implementasi utamanya sudah ada. Pembuka [[03-Execution/14-Rencana-Induk-V2-Canvas-dan-Rilis]] mengoreksi sejarah, tetapi bagian Pendar, kriteria kontrol dan matriksnya masih menyebut rancangan lama. Jadikan D-089–D-092 dan desain 15 sebagai acuan evaluasi sampai dokumentasi diselaraskan.
