---
title: "Roadmap V2.0 dan gate"
type: roadmap
status: draft
updated: 2026-12-24
tags: [voca, v2, roadmap, gate]
---

# Roadmap V2.0 dan gate

Kembali ke [[README|Beranda VOCA]]. Spesifikasi: [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]]. Arsitektur: [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]]. Keputusan: D-070 sampai D-081 di [[06-Project-Management/02-Decision-Log|Decision Log]].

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
| 2 | Port DSP v1 ke node dan Noise Reduction sebagai node offline | Paritas dengan versi Kotlin dalam toleransi | Lolos teknis dengan batas (satu perangkat arm64, Noise Reduction belum diuji dengan model nyata) |
| 3 | Efek kreatif (chorus, doubler, delay, saturasi, filter, reverb, pitch, shimmer) | Lolos dengar dan beban CPU wajar | Lolos dengan catatan (dengar baru lewat speaker, shimmer Signalsmith di atas batas CPU) |
| 4 | Hapus fitur latihan, Room v3, Library, ekspor dasar, preset | Migrasi v1 ke v3 aman, data latihan hilang bersih | Kode selesai, alur utama sudah diuji di HP; uji manual (dengar dan cabut headphone) dijadwalkan sesudah v2.0.0 beres |
| 4b | Ekspor detail dan converter audio | Tiap format terbaca di pemutar lain, lolos uji bit-exact dan loudness | Kode selesai, bit-exact dan loudness lolos di HP; dengar di pemutar lain sesudah v2.0.0 beres |
| 5 | Canvas node editor & UX 3 jalur | Bisa dipakai satu tangan dan dengan TalkBack | Implementasi selesai dan diverifikasi di emulator (`2f5f952`–`c525c36`, `b27b996`); uji kegunaan langsung & TalkBack di HP fisik masih menunggu |
| 6 | Brand Pensl, identitas visual, maskot, dan teks | Brand dipilih user, lolos kontras dan performa | Selesai secara kode dan visual di emulator (`f2bd305`, `3ab51fb`, `053c75b`): Kertas & Pensil, Papan Tulis & Kapur, Architects Daughter, ikon sketsa lengkap, dan maskot stickman tanpa wajah terpadu |
| 7 | Hardening dan uji menyeluruh | Siap uji rilis | Stabilisasi `A1`–`A5`/`B1`–`B5`, lisensi mesin audio, build release, audit manifest/16 KB, dan tes otomatis lulus pada `053c75b`; uji D-084 600s × 7 preset, dengar A/B Pendar, dan uji update V1→V2 di HP fisik belum dijalankan |
| R | Keputusan listing Play | Update `app.project.kel2` atau aplikasi baru diputuskan (D-075) | Diputuskan (D-092): v2.0.0 tetap rilis di `app.project.kel2` (akun kampus); pemisahan repo & akun pribadi pasca-v2.0.0 |
| 8 | Pindah ke repo baru dan rilis 2.0, termasuk video promosi | Tayang di Production | Belum |

Urutan tahap 4 dan 4b boleh bergeser terhadap 3 dan 5 bila ada ketergantungan baru, tapi gate tiap tahap tetap berlaku.

## Status Tahap 0

- Branch dibuat dan di-push, CI di branch aktif. Keputusan D-070 sampai D-076 tercatat (D-077 sampai D-079 menyusul di Tahap 1 dan 2).
- Modul `:spike` (NDK 29.0.14206865, CMake 3.22.1, Oboe 1.11.2, Signalsmith Stretch) berjalan di Infinix X6871. Hasilnya dicatat di [[02-Architecture/08-Hasil-Spike-Mesin-Real-Time]]: 9 node tanpa underrun di buffer 1×, sampai 27 node tanpa underrun selama 11 menit di buffer 2× (DSP dioptimasi).
- Dokumen ini, spesifikasi produk, dan arsitektur ditulis. Belum lewat builder check.
- Penilaian dengar sudah dilakukan lewat speaker HP (belum lewat headphone): semuanya terdengar aman, perbedaan antar varian kecil, dan hanya varian granular dengan feedback 0,38 punya modulasi halus. Ekor reverb yang diuji masih pendek, jadi perilaku ekor panjang belum diketahui. Kedua algoritma pitch (granular dan Signalsmith) dipertahankan sementara, keputusan akhir ditunda.
- Builder check dokumen Tahap 0 dilewati.

## Status Tahap 1 (23 Desember 2026)

Rencana: [[03-Execution/07-Rencana-Implementasi-Tahap-1-Mesin-Inti]]. Dikerjakan di branch `v2/audio-editor` dengan eksekusi native, dua review independen di tengah (setelah Task 5 dan Task 7) dan satu review akhir. Review akhir tidak menemukan Critical. Tiga temuan Important sudah diperbaiki dengan tes yang gagal dulu.

**Yang jadi.** Modul `:engine` (C++17, Oboe 1.11.2, NDK 29.0.14206865, CMake 3.22.1, tiga ABI): executor graf dengan swap crossfade, sumber file berantai (cache PCM), render offline memakai inti yang sama, output Oboe dengan buffer adaptif dan buka ulang stream, JNI 28 fungsi, dan API Kotlin (`GraphSpec`, `GraphValidator`, `GraphCodec`, `PcmCache`, `AudioEngine`, `OfflineExport`). Node yang ada baru empat (Gain, Pan, Delay, Mix) sebagai wadah uji. Efek lain masuk di Tahap 2 dan 3. (Angka ABI dan JNI di bagian ini adalah keadaan akhir Tahap 1; sejak Tahap 2 ABI hanya `arm64-v8a` dan `x86_64`, JNI 31 fungsi.)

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

## Status Tahap 2 (23 Desember 2026)

Rencana: [[03-Execution/08-Rencana-Implementasi-Tahap-2-Port-DSP-dan-Noise-Reduction]]. Dikerjakan di branch `v2/audio-editor` dengan eksekusi native plus hibrida: dua review independen (setelah Task 7 dan review akhir). Review akhir tidak menemukan Critical dan satu Important, yang sudah diperbaiki dengan tes yang gagal dulu.

**Yang jadi.**
- Enam node C++ setara `:dsp`: HPF 4 pole, EQ 3 band, expander, de-esser, kompresor, dan limiter lookahead (latensi 240 frame). Dinamika stereo-linked (detektor `max(|L|,|R|)`), state `double`, koefisien dihitung ulang tiap 32 sampel saat parameter bergerak.
- Pengukur C++ untuk LUFS (BS.1770-4), puncak, dan noise floor yang membaca cache PCM atau WAV float. `AutoLevel` memakainya untuk mengisi pre-gain, ambang expander otomatis, dan gain normalisasi di graf preset; tiga preset studio (natural, podcast, voiceover) menjadi graf 9 node.
- Noise Reduction sebagai node yang hanya ada di Kotlin (`id = 40`): validator menolak bila bukan satu-satunya konsumen `SOURCE` atau bila ada lebih dari satu, `EnginePlanner` melepasnya dan menukar sumber dengan cache hasil render. `NoiseReductionRenderer` di `:app` menulis cache dual-mono lewat adaptor Sherpa (streaming) dan MossFormer (dimuat penuh, dijaga `StudioMemoryGuard`).
- Perbaikan #104: tipe foreground service `mediaProcessing or dataSync` diberikan langsung ke framework di API 35+ (`ServiceCompat` memotong bit `0x2000`).
- ABI hanya `arm64-v8a` dan `x86_64` (D-078), semua `.so` `0x4000`; `:app` bergantung pada `:engine`.

**Hasil uji yang benar-benar dijalankan:**

| Uji | Hasil |
|---|---|
| Tes C++ di host (polos, ASan+UBSan, TSan) | 167 tes, 0 gagal di ketiganya |
| Tes JVM | `:dsp` 69, `:engine` 55, `:app` 148 (sebelum perbaikan temuan review: 54), 0 gagal; `:app:lintDebug` bersih |
| Tes perangkat di Infinix X6871, Android 16 | 15 dari 15 lulus |
| Paritas rantai studio vs `StudioDspChain` (3 preset × 2 skala level) | selisih maksimum 2,1e-7, RMS −156 dB; batas tes 1e-5 dan −130 dB |
| Paritas AutoLevel vs v1 (pre-gain, normalisasi, ambang expander) | cocok dalam sekitar 3e-7 dB; kasus jeda hampir senyap (−112 dBFS) ikut diuji |
| Paritas pengukur C++ vs `:dsp` | LUFS, puncak, dan noise floor sama sampai 3 desimal pada 6 kasus emas |
| Simbol JNI | 31 simbol cocok dengan 31 `external fun` |
| Alignment 16 KB (`check_engine_16kb.sh`, `check_sherpa_16kb.sh`) | 6 `.so` di AAR dan 20 `.so` di APK rilis lolos, tanpa pengecualian |
| Tipe FGS (#104), `dumpsys activity services` di HP | `types=0x00002001` |

**Beban graf preset di HP** (9 node, buffer 2× burst, 10 detik, 256 frame = anggaran 5,33 ms per callback): rata-rata 425 sampai 579 µs per callback (8 sampai 11% anggaran, tiga run), puncak sampai 1.743 µs, xrun 0 setelah detik pertama. Awal putar menghasilkan 0 sampai 1 xrun dan underrun 256 sampai 512 frame karena ring file belum terisi (batas yang sudah dicatat di Tahap 1).

**Temuan review akhir yang diperbaiki:** ambang expander otomatis `AutoLevel` diukur sebelum pre-gain lalu ditambah gain, padahal v1 mengukur sesudahnya. Pengukur membuang jendela di bawah −105 dB, jadi pada rekaman dengan jeda sangat pelan hasilnya bergeser sampai 14 dB (di HP: −42 dB vs −56 dB acuan v1). Sekarang prefiks HPF + pre-gain dirender dan diukur tersendiri bila pre-gain aktif.

**Ruling yang diambil:** batas atenuasi dinormalkan ke 0 di kunci cache untuk model non-DPDFNet; sumber 0 frame dan panjang hasil tidak sama dijadikan kegagalan; LUFS sinyal di bawah 400 ms mengikuti v1 (nilai tanpa gerbang), bukan `-inf` seperti tertulis di rencana; tes paritas perangkat memutar audio hening sebagai penjaga proses; gate xrun graf preset diukur setelah detik pertama.

**Batas verifikasi (belum terverifikasi atau hanya dugaan):**
- Satu perangkat arm64 (Infinix X6871). Paritas di x86_64 hanya diukur di host (glibc), tidak di Android x86_64.
- Adaptor Sherpa dan MossFormer belum dijalankan dengan model nyata; hanya diuji dengan denoiser palsu di JVM. Kualitas dan waktu proses Noise Reduction belum diukur.
- Tes perangkat tanpa audio dibekukan OEM (`do_freezer_trap`). Tes paritas sekarang memutar audio hening sebagai penjaga; tes lain yang berjalan lama tanpa audio tetap berisiko menggantung.
- Noise Reduction memproses mid mono dan menulis dual-mono (R4), jadi lebar stereo sumber hilang di jalur itu.
- Belum terhubung ke UI atau antrean FGS Library (Tahap 4).

**Minor yang ditunda (dari review akhir)**, keputusan sebelum Tahap 4 meng-wire Noise Reduction: cache tanpa kebijakan eviction, ukuran dua kali lipat, dan kunci tanpa versi atau identitas model; sisa `.tmp` bila proses dimatikan paksa; keluaran NaN/Inf dari model belum disanitasi; pembatalan MossFormer baru terasa setelah inferensi selesai; `AudioAnalysis.measure` dan `lastError()` rawan thread; graf valid dengan Noise Reduction melempar exception bila tidak lewat `EnginePlanner`; `AutoLevel` menahan dua WAV sementara dan gagal untuk sumber lebih dari sekitar 3,1 jam (batas RIFF 32-bit); galat penyimpanan penuh di jalur Sherpa dilaporkan sebagai kegagalan model.

## Risiko jadwal dan lingkup

| Risiko | Dampak | Mitigasi |
|---|---|---|
| Lingkup besar (mesin native, graf bebas, banyak efek, brand) | Tahap tidak selesai | Gate per tahap. Batas jumlah node dan efek ditetapkan dari pengukuran, bukan dugaan |
| Kualitas shimmer dan pitch kurang | Reputasi turun | Dengar dulu, bandingkan dua algoritma, tunda shimmer bila belum layak |
| Listing atau kelompok tidak setuju mengganti VOCA | Rilis tertahan | Jalur aplikasi baru disiapkan sejak awal (`applicationId` terpisah di konfigurasi build) |
| Terlalu mirip Purpl | Masalah reputasi atau hukum | Hanya prinsip yang dipakai. Nama, gambar, dan tata letak dibuat sendiri, ditinjau di Tahap 6 |
| Converter melebar jadi editor video | Lingkup melar | Batas tegas: hanya audio |
| HP uji hanya satu | Hasil tidak mewakili perangkat lain | Emulator untuk fungsi, satu HP untuk performa. Dicatat sebagai batas verifikasi |

## Status Tahap 3 (23 Desember 2026)

Rencana: [[03-Execution/09-Rencana-Implementasi-Tahap-3-Efek-Kreatif]]. Dikerjakan di branch `v2/audio-editor` dengan eksekusi native dan satu review akhir independen.

**Yang jadi.** Sembilan node baru di `:engine`: saturasi, tremolo, filter dengan LFO, chorus, doubler, reverb FDN 8 jalur, pitch granular, pitch Signalsmith, dan shimmer. Delay ditambah ping-pong, filter di jalur umpan balik, dan ducking. Tipe node-nya ada di `NodeType` dengan batas dua node berat (`PITCH_HQ` dan `SHIMMER`) per graf. Ada alat render host (`engine_render`) dan `scripts/dengar.py` untuk membuat file dengar.

**Hasil uji yang benar-benar dijalankan:**

| Uji | Hasil |
|---|---|
| Tes C++ di host (polos, ASan+UBSan, TSan) | 211 tes, 0 gagal di ketiganya |
| Tes JVM `:dsp`, `:engine`, `:app` | 69, 58, dan 148 tes, 0 gagal |
| Lint `:app` dan `:engine`, build rilis | lulus |
| Alignment 16 KB pada AAR rilis `:engine` | 6 berkas `.so` semuanya `0x4000` |
| Tes perangkat `:engine` di Infinix X6871 | 19 dari 19 lulus, **sebelum** perbaikan dari review akhir |
| Tes perangkat yang sama, sesudah perbaikan review | 18 dari 19 lulus; gate beban graf kreatif gagal (lihat di bawah) |

**Beban di HP** (Infinix X6871, buffer 2× burst, anggaran 5,33 ms per callback, satu perangkat, sebelum perbaikan review akhir):

| Skenario | Rata-rata | Dari anggaran |
|---|---|---|
| Efek ringan sendirian (saturasi, tremolo, filter, chorus, doubler, delay) | 0,09 sampai 0,25 ms | 2 sampai 5% |
| Reverb sendirian | 1,12 ms (1,57 ms sebelum dimurahkan) | 21% |
| Pitch Signalsmith sendirian | 1,46 ms | 27% |
| Graf kreatif bercabang, shimmer granular | 2,61 ms | 49%, xrun 0 |
| Graf yang sama, shimmer Signalsmith | 3,33 ms | 62%, xrun 0 |
| Dua shimmer Signalsmith dua arah | 4,18 ms, puncak 10,1 ms | 78%, xrun 1 |

Persentase ikut dipengaruhi clock CPU yang turun saat beban ringan. ADPF tetap mati karena pengukuran ulang tidak menunjukkan beda berarti (3,22 ke 3,12 ms).

**Sesudah perbaikan review** (satu kali jalan, 23 Desember 2026): graf kreatif dengan shimmer granular rata-rata 2,84 ms atau 53% anggaran (sebelumnya 49%), xrun 0, di atas batas gate 50%. Graf yang sama dengan Signalsmith 3,49 ms (65%), dua shimmer Signalsmith dua arah 4,22 ms (79%, xrun 1), preset 9 node tetap 18%. Di laptop, waktu proses per node sebelum dan sesudah perbaikan berselisih sekitar 2% secara total, tetapi pengukuran ulang di HP menunjukkan selisihnya nyata (di bawah). Batas tes tidak diubah.

**Pengukuran ulang bergantian** (empat kali tiap versi, suhu baterai 32 °C): kode sebelum perbaikan review 2,69 sampai 2,77 ms (rata-rata 2,73 ms, 51%), kode sesudahnya 2,82 sampai 2,95 ms (rata-rata 2,91 ms, 55%), xrun 0 di semua jalan. Semua angka sesudah perbaikan lebih tinggi daripada semua angka sebelumnya, jadi perbaikan itu menambah beban sekitar 6%. Kode sebelum perbaikan pun sedikit di atas gate 50% pada sesi ini, jadi angka 49% sebelumnya memang di tepi batas.

**Penilaian dengar** (user, lewat speaker, belum lewat headphone): Signalsmith terdengar lebih rapi daripada granular. Kedua algoritma dipertahankan (D-080). File dengar dirender ulang sesudah perbaikan review dan belum didengar lagi.

**Penilaian dengar kedua** (user, lewat IEM, sesudah perbaikan review):

- Shimmer: beda kedua algoritma kecil, Signalsmith tetap lebih baik.
- Pitch halus (15 cent, campuran 50%): versi Signalsmith terdengar seperti filter yang bergoyang, versi granular aman.
- Pitch sedang dan ekstrem: Signalsmith rapi, granular tidak stabil, paling terasa di instrumen.

**Pengukuran sebab** (host, nada sinus tetap 220 dan 880 Hz): Signalsmith tanpa suara asli goyang levelnya 0,3 sampai 1,0 dB, tetapi pada campuran 50% dengan geseran 15 cent naik ke 14 sampai 19 dB. Jadi goyangan di level halus berasal dari suara asli yang dijumlahkan dengan salinan yang sedikit bergeser dan sejajar waktunya, bukan dari algoritmanya. Granular sudah goyang 6 sampai 9 dB walau tanpa suara asli, sifat butir yang tidak disinkronkan. File pembanding ada di `~/Documents/voca-dengar/hasil/10-cek-pitch/` dan belum didengar.

**Temuan review akhir yang diperbaiki** (masing-masing dengan tes yang gagal dulu):

- Shimmer dua arah bisa membesar sendiri setelah sumber berhenti di sebagian nilai `size`. Gain per arah diturunkan dari 0,55 ke 0,33.
- Pitch granular yang dikembalikan ke 0 semitone meninggalkan filter sisir, sehingga pratinjau berbeda dari ekspor.
- Arah atau algoritma shimmer yang dikembalikan memutar lagi suara lama.
- Mematikan filter wet berbunyi klik dan menyimpan suara lama.
- Menggeser waktu tunda (delay, pre-delay, doubler) berbunyi lonjakan. Sekarang crossfade 40 ms.
- Ekor delay panjang terpotong saat ekspor. Batas ekor jadi 20 detik, dengan 2 detik terakhir dipudarkan bila batas tercapai.

**Batas verifikasi dan yang masih terbuka:**

- Perbaikan review akhir belum diuji ulang di HP, termasuk bebannya.
- Gate CPU hanya lolos dengan shimmer granular (bawaan). Shimmer Signalsmith masih di atas 50%.
- Batas dua node berat masih meloloskan empat instans Signalsmith. Diputuskan lagi sebelum canvas (Tahap 5), kemungkinan dengan menghitung instans, bukan node.
- Belum didengar lewat headphone. Uji jangka panjang dan suhu dengan graf kreatif belum ada.
- Modul `:spike` belum dihapus (permintaan user).
- Minor yang ditunda: perpindahan mode filter LP ke BP sempat melewati HP, akhir ramp `size` reverb melompat sampai dua sampel, ekor filter terlalu pendek pada Q dan cutoff rendah, resonansi reverb bisa sekitar +26 dB pada `size` 0 dengan decay 12, dan delay tidak membuang denormal di thread tanpa FTZ. Sudah ditutup, lihat bagian Penutupan Tahap 3 di bawah.

## Status Tahap 3b (23 Desember 2026)

Rencana: [[03-Execution/10-Rencana-Implementasi-Tahap-3b-Efek-Dasar-dan-Shimmer]]. Eksekusi native dengan satu review akhir independen.

**Yang jadi.** Enam node baru (flanger, phaser, vibrato, EQ lima band, lebar stereo, bitcrusher), overdrive dan fuzz di saturasi, chorus sampai lima suara, level wet reverb dan shimmer yang setara masukan, tambahan shimmer (kecerahan, interval, nada ditahan, feed), render graf bercabang di host, dan susunan Kilau Senja.

**Sudah diuji di host:** tes C++ 269 lulus (polos, ASan+UBSan, TSan), tes JVM `:engine`, lint `:app`, build rilis `:engine`, dan alignment 16 KB.

**Temuan review akhir yang diperbaiki** (masing-masing dengan tes yang gagal dulu):

- Menurunkan decay reverb atau shimmer saat diputar membuat wet melonjak 4 sampai 7 dB.
- EQ lima band dan EQ tiga band berbunyi klik saat band dikembalikan ke 0 dB.
- Mengubah laju vibrato atau waktu flanger membunyikan lonjakan nada.
- Fuzz sampai 21 dB lebih keras daripada jenis lembut. Sesudah disetarakan, suara pelan masih naik sekitar 10 dB karena sifat fuzz.
- Jalur `feed` yang mati tetap dihitung. Di laptop beban reverb kembali sama dengan sebelum ada `feed`.

Temuan kecil yang ditunda: ekor reverb ber-feed pada decay sangat pendek bisa terpotong, level wet belum mengompensasi damping, resonansi flanger dan phaser belum dibatasi, dan parser `--graph` mengabaikan salah tulis. Sudah ditutup, lihat bagian Penutupan Tahap 3 di bawah.

**Susunan Kilau Senja terhadap klip Purpl** (dua klip, cara ukur sama dengan [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]]):

| Ukuran | Purpl (vokal / piano) | Kilau Senja (vokal / piano) |
|---|---|---|
| Level sinyal efek terhadap suara asli | +1,7 / +0,6 dB | +1,5 / +2,5 dB |
| Porsi suara asli di hasil | -3,3 / -5,5 dB | -3,8 / -3,5 dB |
| Energi 4 sampai 20 kHz di ekor | -5,8 / -44,9 dB | -14,4 / -44,4 dB |
| Setara RT60 ekor | 8,9 / 8,5 s | 8,3 / 8,2 s |

Level dan panjang ekor sudah dekat. Ekor vokal masih lebih gelap sekitar 9 dB: sebagian karena `holdOnly` menutup kilau pada nada pendek (tanpa `holdOnly` angkanya -8,3 dB). Nilai `damping` 0, `amount` 1, gain 0,65 dan 0,85 disetel dari pengukuran ini, belum dari telinga. Angka ini tidak menilai mana yang lebih enak.

**Uji di HP** (Infinix X6871, 23 Desember 2026, satu kali jalan, buffer 2× burst, anggaran 5,33 ms per callback): 20 tes perangkat `:engine` lulus.

| Skenario | Rata-rata | Dari anggaran | Puncak |
|---|---|---|---|
| Susunan Kilau Senja (shimmer Signalsmith) | 2,26 ms | 42%, xrun 0 | 5,14 ms |
| Susunan yang sama, shimmer granular | 2,37 ms | 45%, xrun 0 | 4,06 ms |
| Graf kreatif Tahap 3, shimmer granular | 2,63 ms | 49%, xrun 0 | 5,61 ms |
| Reverb sendirian | 1,18 ms | 22% | 2,04 ms |
| Chorus sendirian | 0,38 ms | 7% | 0,80 ms |
| Dua shimmer Signalsmith dua arah | 4,20 ms | 79%, xrun 1 | 9,53 ms |

Gate beban 50% lolos. Puncak Kilau Senja hampir menyentuh anggaran, jadi di HP yang lebih lemah masih bisa putus. Angka antarskenario dipengaruhi clock CPU (Signalsmith terukur lebih ringan daripada granular, padahal di laptop sebaliknya), jadi selisih kecil tidak berarti.

**Beban sebelum dan sesudah** (graf kreatif Tahap 3 dengan shimmer granular, HP sama, empat putaran bergantian, semua xrun 0, suhu 36 sampai 38 °C):

| Build | Median per callback | Rata-rata |
|---|---|---|
| `cf44433` (sebelum node bertunda diringankan) | 1,12 ms | 1,11 ms |
| `c4bebb1` (sesudahnya) | 1,07 ms | 1,06 ms |
| `HEAD` sesudah Tahap 3b | 1,22 ms | 1,27 ms |

Selisih `cf44433` dan `c4bebb1` sekitar 5% dan masih di dalam variasi antarputaran (1,02 sampai 1,17 ms), jadi pelonggaran itu tidak terbukti menurunkan beban di HP. `HEAD` sekitar 9% lebih berat daripada `cf44433` karena chorus, shimmer, dan reverb bertambah fitur. Graf yang sama pada pengukuran sebelumnya memakan 49% anggaran, kali ini 19 sampai 28%. Angka beban sangat bergantung pada keadaan HP, termasuk angka gate 42% di atas.

**Purpl asli** sudah dirender langsung lewat REAPER, satu kontrol diubah per render. Hasilnya ada di [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]]. Dua beda terbesar susunan Kilau Senja: bunyi olahan baru muncul 50 ms (Purpl 7 ms), dan ekornya kehilangan oktaf atas karena `holdOnly`.

**Belum dijalankan:**

- File dengar (termasuk `10-susunan`) belum didengar.
- Perbandingan dengar Purpl dan Kilau Senja (`~/Documents/voca-dengar/uji-purpl/banding/`) belum dilakukan. Preset belum diubah.

## Penutupan Tahap 3 (23 Desember 2026)

Semua temuan kecil yang ditunda dari review akhir Tahap 3 dan 3b dibereskan sebelum Tahap 4. Tiap perbaikan diawali tes yang gagal dulu. Hasil Tahap 3c (node Pendar) ada di [[03-Execution/11-Rencana-Implementasi-Tahap-3c-Node-Pendar]].

**Diperbaiki:**

- Pindah mode filter LP ke BP tidak lagi melewati HP. Tiap mode punya bobot ramp sendiri.
- Ramp panjang (misalnya `size` reverb) tidak lagi melompat di sampel terakhir.
- Ekor saat ekspor: tes baru menyapu tiap node di nilai bawaan, semua minimum, semua maksimum, dan tiap parameter di batasnya. Hasilnya HPF, EQ tiga band, saturasi overdrive dan fuzz, serta filter dengan Q rendah masih berbunyi sesudah ekornya habis (sisa -27 sampai -58 dB). Keempatnya sekarang melaporkan ekor yang cukup.
- Flanger dan phaser pada feedback tinggi dibatasi lunak di jalur wet, jadi puncaknya tidak lebih dari 2,0.
- Vibrato melaporkan latensi 2 sampel, jadi jalur sejajarnya ikut ditunda.
- Delay membuang denormal di umpan balik.
- Sampel NaN atau tak hingga dari sumber dinolkan di pintu masuk graf. Sumber yang wajar tetap identik bit demi bit.
- `--graph` menolak sisa kata di baris `node` dan `edge`, juga slot yang bukan angka.

**Dibiarkan, dengan alasan:**

- Resonansi reverb dan shimmer sekitar +26 dB pada setelan ekstrem: jalur wet sudah dibatasi lunak, jadi keluarannya terbatas.
- Ekor reverb ber-feed pada decay sangat pendek: kasus decay minimum dengan feed penuh lolos tes sapuan.
- Level wet turun saat damping dinaikkan: energinya memang dibuang.
- Ambang gate `holdOnly` sekitar -48 dBFS: memisahkan nada dari bunyi ruangan, dan setelan ini yang sudah disetujui di Pendar.
- Tes vibrato lambat memakai sinus: batas puncak pada noise tidak bermakna.

Render Pendar dibandingkan dengan acuan pada enam setelan: bagian yang sama panjang identik bit demi bit.

**Masih terbuka, di luar temuan ini:**

- Uji ulang di HP sesudah semua perbaikan: 20 tes perangkat lulus (angkanya di [[03-Execution/11-Rencana-Implementasi-Tahap-3c-Node-Pendar]]).
- Batas dua node berat menghitung node, bukan instans. Diputuskan sebelum canvas (Tahap 5).
- Minor Noise Reduction Tahap 2 dikerjakan di Tahap 4, sebelum Noise Reduction dipasang.
- Modul `:spike` belum dihapus (permintaan user).

## Status Tahap 4 (23 Desember 2026)

Rencana: [[03-Execution/12-Rencana-Implementasi-Tahap-4-Library-dan-Data]]. Eksekusi native dengan dua review independen (sesudah Task 5 dan review akhir). Task 1 sampai 11 selesai; Task 12 (uji di HP) sudah jalan di Infinix, dengan sisa yang ditulis di bawah.

**Yang jadi.** Fitur latihan dihapus. Room versi 4 dengan migrasi dari v1: hanya rekaman mentah yang dibawa (D-086). Layar Library (cari, ganti nama, duplikat, hapus), rekam, impor audio dan video, layar project dengan pilihan preset dan pembanding A/B (D-085), dan ekspor WAV 16-bit atau M4A di foreground service.

**Temuan review akhir yang diperbaiki** (tidak ada Critical):

- Suara tetap berjalan sesudah pindah ke layar lain, dan cabut headphone tidak menghentikannya.
- Notifikasi mikrofon tertinggal sesudah perekam galat.
- Rekaman lebih dari 3 jam tampak rusak. Sekarang pesannya jelas dan perekam berhenti sebelum batas itu.
- Hapus project meninggalkan audio hasil dekode, dan cache-nya tanpa batas.
- MossFormer2 bisa berjalan dobel.
- Project dengan Noise Reduction tidak bisa dibuka sampai olahannya selesai.
- Stream audio tetap terbuka di latar belakang.
- Batal atau gagal ekspor bisa menghapus berkas lama yang dipilih untuk ditimpa.
- Teks Penyimpanan masih menyebut layar Riwayat.

**Sudah dijalankan:** tes JVM `:dsp`, `:app`, `:engine`, lint, build debug dan rilis, kompilasi tes instrumentasi, audit manifest, alignment 16 KB, dan kecocokan 36 simbol JNI.

**Hasil uji di HP (Infinix X6871, Android 16, build debug):**

- Update dari v1.0.0 (database versi 3) ke V2 (versi 4) dengan `adb install -r`: 3 rekaman pindah ke Library beserta judulnya, preset Studio "Poles saja" jadi preset `natural`, WAV mentah identik (MD5 sama), berkas Studio, PDF, dan tabel latihan terhapus. Tidak ada crash atau galat di logcat.
- Layar project: putar, ganti preset sambil jalan, dan pembanding "Tanpa efek" jalan. Aplikasi ke latar belakang melepas pemutar audio dan posisinya tetap.
- Menyalakan Noise Reduction tanpa model lalu membuka daftar model menghentikan suara dan melepas stream.
- Rekam: foreground service mikrofon (tipe `0x80`) tetap jalan di latar belakang, hasilnya tersimpan, service dan notifikasi hilang sesudah berhenti.
- Impor: WAV mono 44,1 kHz, WAV 24-bit 96 kHz stereo, MP3, M4A, video MP4, dan MP3 10 menit. Semuanya jadi cache PCM 48 kHz.
- Ekspor: WAV 16-bit stereo 48 kHz (-14,2 LUFS, sample peak -1,0 dBFS, true peak +0,1 dBTP) dan M4A AAC (-14,3 LUFS, true peak -0,3 dBTP). Service ekspor bertipe `mediaProcessing` dan `dataSync` (`0x2001`).
- Batal ekspor di tengah proses: dokumen baru yang masih kosong terhapus, berkas lama di folder yang sama tidak berubah.
- Tes instrumentasi: aplikasi 10/10 (termasuk migrasi Room, dekoder `MediaCodec`, ekspor M4A) dan mesin audio 22/22 (termasuk resampler dan `suspendOutput`).
- Noise Reduction dengan GTCRN: diunduh dari Release `models-v1` lewat aplikasi, rekaman 10 menit selesai sekitar 52 detik, batal di tengah jalan mematikan saklar tanpa sisa berkas, dan ekspor memprosesnya sendiri saat cache belum ada (WAV stereo 48 kHz).

**Belum terverifikasi:**

Uji manual berikut dijalankan pemilik proyek sesudah v2.0.0 beres.

- Cabut headphone saat pemutaran.
- Mendengarkan hasil ekspor di pemutar lain.
- Kualitas hasil Noise Reduction di telinga, dan empat model selain GTCRN.
- Pembersihan data v1 yang terputus di tengah jalan: di HP pembersihan selesai sebelum aplikasi sempat dihentikan paksa.
- Batal ekspor saat menimpa berkas lama: pemilih berkas di HP ini tidak mengizinkan memilih berkas yang sudah ada.
- Pesan galat saat mikrofon sedang dipakai aplikasi lain.
- TalkBack dan skala font besar.

**Catatan dari uji HP (belum diubah):**

- Sesudah audio habis, ikon masih "jeda" selama ekor efek berbunyi, padahal posisi sudah di ujung.
- Di layar rekam, tombol "Berhenti dan simpan" lebih tinggi daripada tombol "Jeda".
- Di dialog ekspor, dua pilihan formatnya tidak rata (WAV rata kiri dan terlipat, M4A di tengah).
- Teks model bawaan di pengaturan Noise Reduction masih menyebut fitur v1. Sudah diperbaiki, belum dilihat di HP.

**Masih terbuka:**

- Noise Reduction untuk pratinjau belum di foreground service.
- Menyimpan WAV asli dari rekaman lebih dari 3 jam (Tahap 4b).
- Temuan kecil yang ditunda (bahan Tahap 7):
  - Proses dimatikan di tengah impor bisa meninggalkan `import_<uuid>.media` tanpa baris database dan `import-*.part` di cache.
  - Batal tepat saat impor dicatat bisa meninggalkan baris tanpa berkas. Impor berkas 0 byte hanya menampilkan "Impor gagal". Video impor disimpan utuh, bukan hanya track audionya.
  - MossFormer2 tidak bisa dibatalkan di tengah inferensi.
  - Ruang kosong tidak dicek untuk dekode ulang, Noise Reduction, dan AutoLevel. Rename, duplikat, atau hapus saat penyimpanan penuh bisa membuat aplikasi crash.
  - Hapus cache saat ekspor berjalan menggagalkan ekspor. Cache PCM yang dibuang saat project terbuka menggagalkan analisis preset dan Noise Reduction sampai project dibuka ulang. Pembersihan saat start bisa berbarengan dengan olahan yang dipulihkan.
  - `loadSource` dan penghapusan dokumen berjalan di thread utama.
  - Menggeser lama sebelum putar memenuhi antrean pesan mesin, juga sesudah kembali dari latar belakang. Sesudah audio habis lalu digeser ke ujung, putar perlu dua ketukan.
  - Galat rekaman hampir tidak terlihat karena layar langsung pindah ke project. Library tidak menandai rekaman yang masih berjalan.
  - `FileProvider`, `file_paths.xml`, `exportsDir`, dan `captureRoomSample` tidak terpakai.

**Catatan rilis nanti harus menyebut:** berkas hasil Studio dihapus, catatan dan nilai per rekaman dari v1 tidak dibawa, dan HP 32-bit tidak didukung.

## Status Tahap 4b

Rencana: [[03-Execution/13-Rencana-Implementasi-Tahap-4b-Ekspor-dan-Converter]]. Eksekusi native dengan review independen sesudah Task 7 dan review akhir.

**Yang jadi.** Lembar ekspor dengan format, kualitas, loudness, true peak, metadata, pola nama, dan preset yang bisa disimpan. Converter audio batch. Terima berkas lewat Share. Simpan salinan asli. Layar lisensi LAME.

**Batas yang disengaja:** converter maksimal 100 berkas sekali jalan, loudness dan limiter ditolak untuk audio di atas 3 jam, WAV ditolak di atas batas 4 GB, dan tombol simpan preset hanya ada di ekspor project.

**Temuan review tengah yang diperbaiki:** izin folder tujuan tidak mencakup berkas di dalamnya, resampler native bocor di converter, analisis preset melambat karena true peak selalu dihitung, dan alasan folder tujuan hilang tidak disebut.

**Temuan review akhir yang diperbaiki** (tidak ada Critical):

- Filter Share bisa ditembus dengan `\` di alamat, sehingga aplikasi lain bisa menunjuk berkas lewat provider aplikasi sendiri.
- Ekspor bisa menulis format yang salah bila proses dimatikan sistem saat pemilih berkas terbuka.
- Laporan converter bisa tertimpa ekspor berikutnya atau tidak pernah terlihat. Sekarang disimpan terpisah dan muncul di layar mana pun.
- Dokumen lama bisa terhapus bila gagal dibuka untuk ditimpa.

**Sudah diverifikasi di HP** (Infinix X6871, Android 16, build debug, 24 Desember 2026):

- Tes instrumentasi aplikasi 15/15 dan mesin audio 22/22.
- Converter batch 5 berkas (WAV, MP3, M4A, video MP4, MP3 rusak) ke MP3: 4 tersimpan, 1 gagal dengan alasan dan tetap di daftar.
- Ekspor project 24-bit 96 kHz ke WAV 24-bit, FLAC, AAC, Opus, dan MP3 V2: semua terbaca `ffprobe` di laptop, rate 48 kHz, durasi sesuai, judul dan artis tertulis.
- Loudness diukur dengan `ffmpeg ebur128`: WAV −23,0, AAC −14,0, Opus −16,0, MP3 V2 −16,0 LUFS.
- MP3 CBR 128 (preset Podcast) jatuh di −16,4 sampai −16,5 LUFS dengan true peak −1,2 sampai −1,5 dBTP. LAME menurunkan level sekitar 0,45 dB pada CBR 128 (bawaan preset-nya, terulang dengan LAME di laptop). Masih dalam toleransi ±0,5 LU, jadi tidak dikompensasi.
- WAV 16-bit ke FLAC identik sampel demi sampel. Simpan salinan asli identik byte demi byte dengan rekaman yang tersimpan.
- Share dua berkas (M4A dan video) dari aplikasi Files: "Ubah format saja" mengonversi keduanya dengan nama bentrok diberi "(1)", "Olah dengan efek" membuat dua project. Share lintas profil (pribadi ke profil kerja) juga diterima.
- Sepuluh berkas rekaman yang sudah ada tidak berubah.

**Ditemukan di HP dan diperbaiki:** project baru dari Share atau impor tersembunyi di atas posisi scroll Library, sehingga impor terlihat gagal.

**Belum terverifikasi.** Ikut daftar uji manual sesudah v2.0.0 beres:

- Mendengarkan hasil tiap format di pemutar lain (VLC atau aplikasi musik bawaan).
- Storage penuh, batal di tengah batch converter di HP, dan batch besar dengan layar mati.
- Layar Lisensi LAME, TalkBack, dan skala font besar.

**Catatan dari uji HP (belum diubah):** Share dari aplikasi Files di HP ini membuka aplikasi dalam jendela mengambang, bukan layar penuh.

**Temuan kecil yang ditunda (bahan Tahap 7):**

- Disk penuh di tengah master atau render native dilaporkan "Ekspor gagal". Pengukuran loudness tidak bisa dibatalkan dan tidak berprogres. Simpan salinan asli tidak menyebut ruang penuh.
- "Sama dengan sumber" pada ekspor project berarti 48 kHz stereo, bukan rate dan channel rekaman aslinya.
- Share saat impor lain berjalan bisa menimpa pesan gagal sebelumnya. Sebagian berkas yang ditolak atau melewati 100 tidak diberi pesan. Laporan impor banyak berkas tidak menyebut nama berkas.
- "Olah dengan efek" kembali ke Library tanpa peringatan, termasuk saat Noise Reduction sedang berjalan atau daftar converter sudah disusun.
- Daftar converter hilang bila proses dimatikan sistem. Berkas tanpa durasi melewati cek ruang dan batas 3 jam.
- Salinan asli ditulis tanpa foreground service, jadi proses yang dimatikan sistem meninggalkan berkas terpotong.

**Sebelum rilis (Tahap 8):** tambahkan baris hak cipta LAME di layar lisensi, ganti tautan sumbernya ke tag atau commit di repo baru, dan tampilkan lisensi Oboe serta Signalsmith.

## Checkpoint 24 Desember 2026 dan urutan revisi menuju v2.0.0

Kerangka awal paket 4c dan 5a–5e (Room v5, `ProjectDocument`, `GraphCanvas`, `GraphList`, `EffectPanel`, `PendarMacro`, sampel `After Rain`, `AudioLeases`, serta progres `AutoLevel` dan cek ruang `NoiseReductionRenderer`) sudah dirapikan dan di-commit sebagai checkpoint di `v2/audio-editor`.

Keputusan terbaru tercatat di [[06-Project-Management/02-Decision-Log]] (D-089 sampai D-092), audit di [[06-Project-Management/04-Audit-Pensl-V2-24-Des]], dan rencana stabilisasi di [[03-Execution/16-Rencana-Stabilisasi-Pensl-V2]].

## Status Fase 1–4 (kandidat `053c75b`, 24 Desember 2026)

Seluruh fase implementasi utama di branch `v2/audio-editor` sudah selesai secara kode dan ter-commit lokal (13 commit di depan `origin/v2/audio-editor`, belum di-push):

- **Fase 1 (`9615398`) — Revisi Pendar Opsi A (D-089):** preset Pendar dibangun sebagai graf DAG multi-node (11 node) dengan DSP Chorus/Shimmer yang ditingkatkan.
- **Fase 2 (`4aacd06`–`c525c36`) — UX 3 jalur (D-090):** Beranda terpadu, Simple Mode dan Canvas Mode, NR sebagai node nyata pertama setelah Sumber, loop & ekor playback, waveform proses, drag dual-mode, edge auto-pan, `AddNodeSheet` berkategori, `EffectPanel` expandable, dan `GraphList` ringan.
- **Fase 3 (`f2bd305`, `3ab51fb`, `053c75b`) — Identitas Pensl (D-091):** tema Kertas & Pensil (terang) dan Papan Tulis & Kapur abu arang (gelap), `SketchStyle.kt` Opsi B, font `Architects Daughter` (SIL OFL 1.1) + `Instrument Sans` tabular, seluruh ikon UI bergaya sketsa (termasuk ikon bintang `Shimmer`), maskot stickman tanpa wajah terpadu (`PenslStickman`: `GROOVING`, `LEANING`, `SITTING_DRAWING`) menyatu di margin tanpa bingkai/card, serta ikon launcher/splash tanpa wajah.
- **Fase 4 (`b27b996`, `9426e8f`) — Stabilisasi & hardening:** perbaikan `A1`–`A5` dan `B1`–`B5` (penanganan dokumen lama ID 35 tanpa kehilangan data, pemulihan NR bersama di 3 mode, sinkronisasi kolom Room ke revisi valid, kunci edge `Source → NR`, sinkronisasi `processedWaveform`, layout landscape 2 kolom, auto-focus zoom rendah, decoupling floating player, semantics TalkBack, dan penulisan ulang `EditorJourneyTest`), tes cabang Pendar di C++, serta lisensi `Oboe`/`Signalsmith` di `AboutSettingsScreen`.

**Hasil verifikasi aktual pada kandidat `053c75b`:**

| Pemeriksaan | Hasil |
|---|---|
| Build Gradle lengkap (`:dsp:test`, `:engine:testDebugUnitTest`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:assembleRelease`, `:engine:assembleRelease`) | `BUILD SUCCESSFUL` (59 detik, 0 error) |
| Tes JVM | `:app` 333/333, `:engine` 66/66, `:dsp` 69/69 (total 468/468 lulus, 0 gagal, 0 dilewati) |
| Lint `:app` (`lintDebug` + `lintVitalRelease`) | 0 error, 29 warning (turun dari baseline 53) |
| Audit manifest (`scripts/check_manifest.sh`) | Lulus (10 izin sesuai daftar, 2 komponen `exported=true`, FGS `0x80` dan `0x2001`) |
| Alignment 16 KB (`check_sherpa_16kb.sh`, `check_engine_16kb.sh`) | `zipalign -c -P 16 4` PASS; `engine-release.aar` 8/8 `.so` `0x4000`; `app-release-unsigned.apk` 22/22 `.so` `0x4000` |
| Artefak rilis lokal | `app-release-unsigned.apk` 75 MB, `engine-release.aar` 1,9 MB |
| Tes instrumentasi `Pixel_10a` (paket standar `app.project.kel2`) | 17/19 lulus (`VocaMigrationTest` 7/7, `CodecEncoderTest` 6/6, `MediaCodecDecoderTest` 3/3, `ExampleInstrumentedTest` 1/1); 2 dilewati lewat `assumeTrue` (`EditorJourneyTest` memerlukan `-PisolatedTest`, `PresetPlaybackTest` memerlukan `-e presetSeconds`) |
| C++ ASan+UBSan & TSan (tidak ada perubahan di `engine/` antara `9426e8f` dan `053c75b`) | 100% lulus pada `9426e8f` (ASan+UBSan 342,84 s; TSan 477,39 s) |
| Verifikasi visual `Pixel_10a` terang & gelap | Layar Library kosong, Appearance (transisi pensil ↔ kapur), About (`SITTING_DRAWING` utuh di atas fold), Simple, Canvas, `AddNodeSheet`, menu `More options`, `ExportSheet`, dan ikon launcher app drawer sudah diperiksa |

**Belum terverifikasi (butuh HP fisik & persiapan rilis):**

- `PresetPlaybackTest -e presetSeconds 600` (D-084) untuk seluruh 7 preset di perangkat fisik.
- `EditorJourneyTest` dengan paket `-PisolatedTest` pada `053c75b` (terakhir lulus `OK (1 test)` pada `b27b996` / `9426e8f`).
- Evaluasi dengar A/B preset Pendar (setelan netral saat ini vs variasi harmoni/saturasi ringan) dan kualitas NR pada rekaman nyata.
- Uji update V1 (`versionCode = 1`) → V2 (`versionCode = 2`) di HP fisik berisi data lama.
- Uji manual cabut headphone, rotasi saat putar, storage penuh, Share lintas aplikasi, TalkBack menyeluruh, serta aset/listing Play Store **Pensl** (akun kampus, D-092).
- Push branch `v2/audio-editor` ke remote dan pembuatan AAB bertanda tangan (`bundleRelease`).

