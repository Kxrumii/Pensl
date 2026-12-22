---
title: "Roadmap V2.0 dan gate"
type: roadmap
status: draft
updated: 2026-12-22
tags: [voca, v2, roadmap, gate]
---

# Roadmap V2.0 dan gate

Kembali ke [[README|Beranda VOCA]]. Spesifikasi: [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]]. Arsitektur: [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]]. Keputusan: D-070 sampai D-076 di [[06-Project-Management/02-Decision-Log|Decision Log]].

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
| 1 | Mesin audio inti `:engine` (executor graf, Oboe, render offline, JNI) | Pratinjau dan ekspor identik, tanpa klik saat graf berubah | Belum |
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
- Belum ada penilaian kualitas suara: itu butuh dengar langsung (file WAV pembanding ada di HP). Sisa Tahap 0 sebelum lanjut Tahap 1: dengar WAV, putuskan algoritma pitch awal, dan builder check dokumen.

## Risiko jadwal dan lingkup

| Risiko | Dampak | Mitigasi |
|---|---|---|
| Lingkup besar (mesin native, graf bebas, banyak efek, brand) | Tahap tidak selesai | Gate per tahap. Batas jumlah node dan efek ditetapkan dari pengukuran, bukan dugaan |
| Kualitas shimmer dan pitch kurang | Reputasi turun | Dengar dulu, bandingkan dua algoritma, tunda shimmer bila belum layak |
| Listing atau kelompok tidak setuju mengganti VOCA | Rilis tertahan | Jalur aplikasi baru disiapkan sejak awal (`applicationId` terpisah di konfigurasi build) |
| Terlalu mirip Purpl | Masalah reputasi atau hukum | Hanya prinsip yang dipakai. Nama, gambar, dan tata letak dibuat sendiri, ditinjau di Tahap 6 |
| Converter melebar jadi editor video | Lingkup melar | Batas tegas: hanya audio |
| HP uji hanya satu | Hasil tidak mewakili perangkat lain | Emulator untuk fungsi, satu HP untuk performa. Dicatat sebagai batas verifikasi |
