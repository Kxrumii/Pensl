---
title: "Roadmap V2.0 dan gate"
type: roadmap
status: draft
updated: 2026-12-23
tags: [voca, v2, roadmap, gate]
---

# Roadmap V2.0 dan gate

Kembali ke [[README|Beranda VOCA]]. Spesifikasi: [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]]. Arsitektur: [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]]. Keputusan: D-070 sampai D-079 di [[06-Project-Management/02-Decision-Log|Decision Log]].

## Cara kerja V2 (berbeda dari v1)

- Satu branch: `v2/audio-editor`, dari `main` di `d630302`. Tanpa issue, tanpa PR ke `main`. `main` tetap arsip v1 dan tidak diubah.
- Branch di-push berkala ke `origin/v2/audio-editor`. CI jalan saat push ke `v2/**` (perubahan workflow hanya ada di branch).
- Satu commit satu perubahan. Judul commit menyebut apa perubahannya.
- Tiap tahap: rencana implementasi rinci, kerjakan, tes, review independen, lalu commit dan push. Tahap berikutnya baru dimulai setelah gate lolos.
- Tanpa tenggat. Waktu mengikuti gate kualitas (D-076).
- Setiap langkah rilis (unggah AAB, track Play Console, repo baru) minta persetujuan eksplisit.
- Dependency baru butuh izin per dependency. Sudah disetujui: NDK, CMake, Oboe, Signalsmith Stretch. Belum: LAME, font tulisan tangan.

## Tahap dan gate

| Tahap | Isi | Gate lolos bila | Status |
|---|---|---|---|
| 0 | Branch, keputusan, dokumen vault, spike mesin real-time | Graf 8 sampai 10 node berjalan tanpa putus di HP uji | Lolos teknis dengan batas (belum didengar, satu perangkat) |
| 1 | Mesin audio inti `:engine` (executor graf, Oboe, render offline, JNI) | Pratinjau dan ekspor identik, tanpa klik saat graf berubah | Lolos teknis dengan batas (satu perangkat, belum didengar, uji cabut headphone manual belum) |
| 2 | Port DSP v1 ke node dan Noise Reduction sebagai node offline | Paritas dengan versi Kotlin dalam toleransi | Belum |
| 3 | Efek kreatif (chorus, doubler, delay, saturasi, filter, reverb, pitch, shimmer) | Lolos dengar dan beban CPU wajar | Belum |
| 4 | Hapus fitur latihan, Room v3, Library, ekspor dasar, preset | Migrasi v1 ke v3 aman, data latihan hilang bersih | Belum |
| 4b | Ekspor detail dan converter audio | Tiap format terbaca di pemutar lain, lolos uji bit-exact dan loudness | Belum |
| 5 | Canvas node editor | Bisa dipakai satu tangan dan dengan TalkBack | Belum |
| 6 | Brand, identitas visual, dan teks | Brand dipilih user, lolos kontras dan performa | Belum |
| 7 | Hardening dan uji menyeluruh | Siap uji rilis | Belum |
| R | Keputusan listing Play | Update `app.project.kel2` atau aplikasi baru diputuskan (D-075) | Belum |
| 8 | Pindah ke repo baru dan rilis 2.0, termasuk video promosi | Tayang di Production | Belum |

Urutan tahap 4 dan 4b boleh bergeser terhadap 3 dan 5 bila ada ketergantungan baru, tapi gate tiap tahap tetap berlaku.

## Status Tahap 0

- Branch dibuat dan di-push, CI di branch aktif. Keputusan D-070 sampai D-076 tercatat.
- Modul `:spike` (NDK 29.0.14206865, CMake 3.22.1, Oboe 1.11.2, Signalsmith Stretch) berjalan di Infinix X6871. Hasilnya dicatat di [[02-Architecture/08-Hasil-Spike-Mesin-Real-Time]]: 9 node tanpa underrun di buffer 1×, sampai 27 node tanpa underrun selama 11 menit di buffer 2× (DSP dioptimasi).
- Dokumen ini, spesifikasi produk, dan arsitektur ditulis. Belum lewat builder check.
- Penilaian dengar sudah dilakukan lewat speaker HP (belum lewat headphone): semuanya terdengar aman, perbedaan antar varian kecil, dan hanya varian granular dengan feedback 0,38 punya modulasi halus. Ekor reverb yang diuji masih pendek, jadi perilaku ekor panjang belum diketahui. Kedua algoritma pitch (granular dan Signalsmith) dipertahankan sementara, keputusan akhir ditunda.
- Builder check dokumen Tahap 0 dilewati.

## Status Tahap 1 (23 Desember 2026)

Rencana: [[03-Execution/07-Rencana-Implementasi-Tahap-1-Mesin-Inti]]. Dikerjakan di branch `v2/audio-editor` dengan eksekusi native, dua review independen di tengah (setelah Task 5 dan Task 7) dan satu review akhir. Review akhir tidak menemukan Critical. Tiga temuan Important sudah diperbaiki dengan tes yang gagal dulu.

**Yang jadi.** Modul `:engine` (C++17, Oboe 1.11.2, NDK 29.0.14206865, CMake 3.22.1, tiga ABI): executor graf dengan swap crossfade, sumber file berantai (cache PCM), render offline memakai inti yang sama, output Oboe dengan buffer adaptif dan buka ulang stream, JNI 28 fungsi, dan API Kotlin (`GraphSpec`, `GraphValidator`, `GraphCodec`, `PcmCache`, `AudioEngine`, `OfflineExport`). Node yang ada baru empat (Gain, Pan, Delay, Mix) sebagai wadah uji. Efek lain masuk di Tahap 2 dan 3.

**Hasil uji yang benar-benar dijalankan:**

| Uji | Hasil |
|---|---|
| Tes C++ di host (polos, ASan+UBSan, TSan) | 104 tes, 0 gagal di ketiganya |
| Tes JVM `:engine` | 20 tes, 0 gagal (OfflineExportCancelTest dijalankan tiga kali berturut-turut) |
| Tes JVM `:dsp` dan `:app` | lulus |
| Tes perangkat di Infinix X6871, Android 16 | 9 dari 9 lulus |
| Paritas pratinjau dan ekspor | keluaran real-time yang ditangkap identik bit dengan render offline (graf Gain + Pan + Delay + Mix) |
| Simbol JNI | 28 simbol `Java_id_voca_engine_NativeEngine_*` di `libengine.so` arm64 cocok dengan 28 `external fun` |
| Alignment 16 KB (`scripts/check_engine_16kb.sh` pada AAR release) | `.so` arm64-v8a dan x86_64 semuanya `0x4000`. armeabi-v7a `libengine.so` dan `libc++_shared.so` `0x1000` (lihat batas) |
| Ukuran | `libengine.so` release: arm64 148.288 byte, x86_64 148.944 byte, armeabi-v7a 87.320 byte. AAR release sekitar 1,89 MB |

**Angka dari HP** (Infinix X6871, MT6895, suhu baterai sekitar 33 °C; 256 frame pada 48 kHz = anggaran 5,33 ms per callback). Diukur dari log tes perangkat, satu perangkat saja:

| Skenario | Hasil |
|---|---|
| Graf 40 node, 10 detik, buffer 2× burst | rata-rata 855 µs per callback (sekitar 16% anggaran), puncak 1.646 µs (sekitar 31%), xrun 0 |
| Graf 4 node (paritas) | rata-rata sekitar 110 µs, puncak di bawah 400 µs |
| API stream yang didapat | AAudio, mode LowLatency, sharing Shared (Exclusive tidak diberikan), latensi sekitar 19 sampai 24 ms pada buffer 512 |
| Buffer adaptif | 24 xrun suntikan menaikkan buffer dari 512 ke 1.024 (4× burst) dan berhenti di batas itu |
| Buka ulang stream paksa | posisi dan graf bertahan, callback berlanjut, hitungan buka ulang 1 |

**Temuan review akhir yang diperbaiki** (masing-masing dengan tes yang gagal dulu): `enableCapture` saat stream sudah jalan menimpa buffer yang sedang ditulis (heap-use-after-free, terbukti lewat ASan), `play()` gagal dengan pesan menyesatkan selama stream dibuka ulang, dan pembatalan ekspor bisa terlambat atau tidak sampai ke native saat semua thread Default sibuk.

**Batas verifikasi (belum terverifikasi):**
- Satu perangkat (Infinix X6871). Tidak ada perangkat lain dan tidak ada emulator.
- Uji cabut headphone dan putus Bluetooth secara manual belum dilakukan. Buka ulang stream baru diuji lewat kait uji, dan reviewer mencatat jalur "Oboe sudah menutup stream sendiri" belum tercakup (xrun stream itu bisa hilang).
- Mode Exclusive tidak didapat di HP uji, jadi latensi di atas adalah mode Shared.
- Suara hasil mesin belum didengar: yang diuji hanya noise dan graf sederhana. Penilaian dengar efek ada di Tahap 3.
- Belum ada efek kreatif, Noise Reduction, atau resampling di mesin.
- Awal `play` setelah `setLoop` atau `seek` mengandung sekitar 10,7 ms senyap (512 frame) karena ring file harus terisi ulang; dropout singkat saat scrub mungkin terjadi. Perlu prebuffer sebelum Tahap 5.
- armeabi-v7a beralignment `0x1000`. Diputuskan informasional karena persyaratan 16 KB berlaku untuk ABI 64-bit. Pernyataan resmi Google soal pengecualian 32-bit tidak eksplisit; bila ternyata salah, armeabi-v7a dilepas dari `abiFilters`.
- Tes perangkat tanpa audio diam-diam menggantung di HP uji karena proses tes dibekukan OEM (`do_freezer_trap`), jadi perilaku yang tidak melibatkan pemutaran diuji di JVM.
- Ekor efek yang terpotong saat graf diganti (keputusan D-077, opsi a) belum didengar langsung; dengar saat Tahap 3.

Minor yang ditunda dan ruling selama pengerjaan dicatat di ledger lokal pengerjaan (tidak di-commit) dan diringkas ke Decision Log bila perlu.

## Risiko jadwal dan lingkup

| Risiko | Dampak | Mitigasi |
|---|---|---|
| Lingkup besar (mesin native, graf bebas, banyak efek, brand) | Tahap tidak selesai | Gate per tahap. Batas jumlah node dan efek ditetapkan dari pengukuran, bukan dugaan |
| Kualitas shimmer dan pitch kurang | Reputasi turun | Dengar dulu, bandingkan dua algoritma, tunda shimmer bila belum layak |
| Listing atau kelompok tidak setuju mengganti VOCA | Rilis tertahan | Jalur aplikasi baru disiapkan sejak awal (`applicationId` terpisah di konfigurasi build) |
| Terlalu mirip Purpl | Masalah reputasi atau hukum | Hanya prinsip yang dipakai. Nama, gambar, dan tata letak dibuat sendiri, ditinjau di Tahap 6 |
| Converter melebar jadi editor video | Lingkup melar | Batas tegas: hanya audio |
| HP uji hanya satu | Hasil tidak mewakili perangkat lain | Emulator untuk fungsi, satu HP untuk performa. Dicatat sebagai batas verifikasi |
