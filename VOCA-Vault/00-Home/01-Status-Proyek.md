---
title: "Status Proyek VOCA"
type: project-status
status: needs-review
updated: 2026-12-25
tags: [voca, pensl, project-status]
---

# Status Proyek VOCA

Kembali ke [[README|Beranda VOCA]].

## Status per 21 Desember 2026

Arah terbaru dirangkum di [[01-Product/03-Redesign-Ruang-Latihan]] dan [[06-Project-Management/02-Decision-Log]]. Backlog ada di GitHub (issue #1 sampai #28), petanya di [[03-Execution/02-Daftar-Issue-VOCA]].

| Area | Status | Catatan |
|---|---|---|
| Arah produk | Disepakati | Ruang latihan vokal modular, Hybrid Home, Grid Canvas multipage, Studio terpisah untuk v1 (D-018 sampai D-030) |
| Batas v1 | Disepakati | Canvas ringkas ditambah build pengaman (D-031), dan streaming Studio ikut v1.0 (D-036). Fallback: streaming atau canvas menjadi v1.1 |
| Syarat tugas | Diketahui | CRUD dan rilis di Google Play. Tanpa demo (D-032) |
| Platform | Berjalan | Android native, Kotlin, Jetpack Compose |
| Perekaman | Di `main`, pemulihan dicoba di HP | Rekaman terputus dipulihkan dan peringatan mikrofon dibisukan sudah ada (#7, PR #25). Panggilan masuk belum dicoba |
| Memori Studio | Guard dan streaming di `main` | Guard dan `largeHeap` (#8, PR #26) dan pemrosesan per potongan (#27, PR #37): puncak heap Java 3 sampai 27 MB untuk rekaman 1 sampai 20 menit (emulator). Kualitas suara pada ucapan nyata belum didengar |
| Noise Reduction | Di `main` | Lima model neural network yang diunduh sekali. Mirror di GitHub Release `models-v1`, atribusi lisensi, dan peringatan jaringan berbayar (#10, PR #36). Unduhan dari Release belum dicoba di HP |
| Analisis ucapan | Tidak masuk v1 | STT, WPM, filler dan monotone ditunda (D-004 sampai D-007 SUPERSEDED) |
| Bahasa | Di `main` | Indonesia dan English (#9, PR #30; D-034). `values/` English (default), `values-in/` Indonesia. Layar utama dicek di HP dalam bahasa Indonesia pada 19 Desember. Panel izin mikrofon, dialog offline, dan dialog jaringan berbayar belum dilihat dalam bahasa Indonesia |
| Pemrosesan Studio di latar | Di `main`, sebagian dicoba di HP | Foreground service `mediaProcessing\|dataSync` dengan progres dan tombol batal (#46, PR #47; D-048). Dicoba di emulator (rekaman 3:46 dan WAV sintetis 8 menit) dan di HP dengan rekaman 21 detik, termasuk tombol batal. Rekaman panjang di HP dengan VOCA ditinggal ke aplikasi lain belum tercatat |
| Mode Noise Reduction saja | Di `main`, sebagian dicoba di HP | Tanpa DSP (#48, PR #49; D-049). Jalur streaming Sherpa dan switch mati dicoba di HP. Jalur MossFormer2 dan pemulihan mode saat layar dibuka lagi belum dicoba |
| Tampilan | Di `main`, sebagian dicoba di HP | Tema Studio dan Paper, pilihan Mode dan Tema di Settings, dan semua layar memakai komponen yang sama (#54, PR #55; D-051). Dicoba di HP pada layar utama dan Practice Review sudah mengikuti desain baru (#87). Tema Paper dan Page Overview belum dilihat |
| Canvas | Di `main` | Skema v2 dan migrasi (#38), workspace dan Session ke Take (#39), Hybrid Home (#40), preset halaman (#41), Review Sesi (#42), History global (#43), tes inti (#44). Diuji di emulator, belum di perangkat fisik. Mekanik dirapikan: tinggi baris mengikuti font scale, geser untuk menyusun ulang, dan Timer mulai bersama rekaman (#50, PR #51; D-050), dicoba di HP |
| Redesign UI/UX v1.0 | Di `main`, diuji di HP | Home hub tanpa navbar, Record satu layar dengan pemutar dan ekspor, Settings dipisah, dan motion (D-053 sampai D-058). Uji menyeluruh di HP pada 19 Desember menghasilkan 22 temuan yang diperbaiki di #84, #86, #88, dan #90 (D-060 sampai D-064). Baseline Profile ditunda ke 1.0.1. Riwayat versi hasil dan import audio ke v1.1 (D-057). Hasil dan batas pengujiannya ada di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] |
| Transisi dan data kosong | Di PR #96, sebagian diuji di HP | Fade-through untuk semua layar dan tidak ada lagi nilai awal palsu di layar daftar (D-066). Kedip kartu "belum ada project" di Practice hilang. Jank versi Google tidak membaik di build debug (Practice 3,4% ke 3,3%, History 3,0% ke 4,4%), jadi "mulus" belum diklaim. Keadaan nol project, tema Paper, dan predictive back belum dicek di HP |
| README dan catatan rilis | Di PR #96 | README ditulis ulang dan catatan rilis 1.0.0 ada di `docs/RELEASE_NOTES_1.0.0.md`. Lisensi repo belum ditetapkan (D-067). GitHub Release v1.0.0 (pre-release, tanpa biner) dibuat setelah merge |
| Build rilis | AAB bertanda tangan sudah diunggah | AAB 1.0.0 (versionCode 1) dibuat dari `main` dengan keystore rilis milik pemilik akun, diunggah ke Internal testing, lalu dipasang dari Play di HP dan diuji. Bukti ukuran, tanda tangan, dan alignment ada di [[05-Release/01-Checklist-Rilis-Play-Store]] bagian "Verifikasi AAB 1.0.0 dan Internal testing". Verifikasi R8 dan 16 KB (#31), signing dan CI (#32), ukuran (#33), privacy policy dan listing (#34), ikon dan splash (#35) |
| Repo dan CI | Siap | `Kxrumii/VOCA`, riwayat bersih, CI hijau, ruleset `main` aktif (D-035) |
| `applicationId` | Selesai | `app.project.kel2` (D-013) |
| Play Console | Production tayang | Rilis Production 1 (1.0.0) terlihat tayang 21 Desember 2026: dasbor menunjukkan rilis terbaru 100% tanpa perubahan yang belum dipublikasikan, dan halaman publik listing bisa dibuka tanpa login (https://play.google.com/store/apps/details?id=app.project.kel2). Dikirim 20 Desember 2026 dengan AAB yang sama dengan Internal testing. Ikut terkirim: listing Indonesia (default) dan English, 177 negara/wilayah ditambah "tempat lainnya di dunia" (D-069), rating konten, target audiens 13 tahun ke atas, URL kebijakan privasi, Data safety, kategori Musik & Audio, dan deklarasi foreground service untuk tiga tipe dengan dua video demo. Google tidak meminta klarifikasi sampai rilis tayang. Akun tester masih melihat label beta internal karena build Production dan Internal testing sama-sama versionCode 1. Rincian ada di [[05-Release/01-Checklist-Rilis-Play-Store]] bagian "Pengajuan Production 1.0.0" |
| Tenggat | 8 Januari 2027 | Production di Google Play (D-010, D-012) |
| Backlog 1.0.1 | Dibuat | #101 (picker ekspor), #102 (Timer di semua halaman), #103 (Baseline Profile dan ukur build rilis), #104 (perbaikan tipe foreground service Studio: `mediaProcessing` terpotong `ServiceCompat`), #105 (landscape, v1.1). Tidak ada yang menghalangi Production |

PR pekerjaan v1.0 (#30 sampai #55) di-merge ke `main` pada 18 Desember 2026, disusul perbaikan hasil uji HP (#84, #86, #88, #90) pada 19 Desember. Perbaikan lanjutan (#96, #98, #100) masuk pada 20 Desember, disusul build bertanda tangan dan uji Internal testing. Yang tersisa bukan kode fitur, tetapi formulir Play Console, aset listing, dan pengajuan ke Production. Peta PR ada di [[03-Execution/02-Daftar-Issue-VOCA]].

## Status branch `v2/audio-editor` (Pensl V2.0 — 25 Desember 2026)

Pengembangan V2.0 dengan identitas **Pensl** (D-089 sampai D-092) berjalan di branch `v2/audio-editor` dan belum di-merge ke `main`. Rincian ada di [[03-Execution/06-Roadmap-V2]], [[03-Execution/14-Rencana-Induk-V2-Canvas-dan-Rilis]], [[03-Execution/16-Rencana-Stabilisasi-Pensl-V2]], [[04-Quality/04-Validasi-D084-Pensl-V2]], dan [[06-Project-Management/02-Decision-Log]].

| Area V2.0 | Status | Catatan |
|---|---|---|
| Preset Pendar & mesin DAG | Selesai & terverifikasi (`9615398`, `9426e8f`, `5dc2f02`) | Graf DAG 11 node (D-089). ADPF Oboe aktif + optimasi DSP *bit-exact* (`processMono`, fast-path `readSixPoint`, cache tap `ShimmerReverb` & `makeup` `Saturation`). 310/310 tes C++ host lulus (`Release`, `ASan+UBSan`, `TSan`). Hasil uji dengar A/B (`after_rain` & `speech_in`) mempertahankan `pendar_default` |
| Uji beban D-084 di HP fisik | Tahap 1 ditutup (`5dc2f02`, [[04-Quality/04-Validasi-D084-Pensl-V2]]) | Pada Infinix X6871 (Android 16, MT6896): `pendar` 600 dtk mencatat `59,78%` (`burst=2`, 1× stall `10,99 ms` di dtk 166 lalu 0 xrun 434 dtk sisa) dan `37,71%` (`burst=3`, 1× preemption OS `32,41 ms` di dtk 526). `CallbackProbe` membuktikan xrun berasal dari preemption paksa scheduler OS, bukan DSP atau pembaca berkas. `burstMultiplier` tetap `2` adaptif s/d `4`. Enam preset ringan belum diulang 600 dtk pasca-`5dc2f02` |
| UX 3 jalur, landscape, grup & aset Figma | Selesai & terverifikasi (`52747b0`, `661b68e`, `0592590`, `975492d`) | Aset vektor 100% dari Figma `Pensl Assets` (D-091), `CompactInputDialog` + sheet 2 kolom landscape, hapus massal & grup proyek satu tingkat (Room v6, `MoveGroupSelection.Uniform`/`Mixed`), audio contoh **Sketsa Terakhir** (*Last Sketch*, Salamander Grand Piano V3 CC-BY 3.0), tema **Pensil** / **Kapur** kontras tinggi, pemilih model NR di Simple Mode, audit i18n EN/ID, tagline `Sound sketches, right on your device.`, serta animasi ringan `Reduce Motion` |
| Migrasi, codec & upgrade V1→V2 | Lulus di HP fisik & emulator | **17/17 lulus** di Infinix X6871 (`app.project.kel2.v2test`, `-e foreground true`): `VocaMigrationTest` (7/7 pada v1→5), `MediaCodecDecoderTest` (3/3), `CodecEncoderTest` (6/6: WAV/AAC/MP3/Opus/Tags/FLAC), `FrozenExportTest` (1/1). `VocaMigrationTest` **8/8 lulus** (termasuk `5 → 6`) di `Pixel_10a` API 36. Uji upgrade APK-ke-APK `v1.0.0` → `v2.0.0` di `Pixel_10a` lulus tanpa crash |
| Cache LRU, CI & dokumentasi rilis | Selesai & terverifikasi | Batas cache LRU otomatis diperketat (`300 MiB` PCM + `200 MiB` NR; waktu pakai PCM dicatat di memori agar kunci hash NR tetap valid). **484/484 tes JVM** (`69` `:dsp`, `66` `:engine`, `349` `:app`), `lintDebug` 0 error / 25 warning. Race `EditorJourneyTest` diperbaiki (menunggu tombol `isEnabled()`) dan suite emulator terisolasi (`Pixel_10a`) lulus (`24` dijalankan, `0` gagal, `1` skip `measureBundledPresets`) + `check_android_journeys.py` OK. Screenshot Play Store (`1080×2424`) & README (`540×1212`), `README.md`, listing ID/EN, dan `docs/RELEASE_NOTES_2.0.0.md` sudah diperbarui |
| Gerbang sebelum rilis Play (akun kampus, D-092) | Menunggu persetujuan rilis | PR `v2/audio-editor` → `main`, tag `v2.0.0`, serta build `bundleRelease` bertanda tangan dan unggah ke Play Console setelah persetujuan eksplisit |

## Asumsi yang tidak boleh dianggap fakta

- Semua perangkat sasaran mendukung perekaman 48 kHz secara identik.
- Kecepatan (RTF) tiap model Noise Reduction di perangkat sasaran. Angka di katalog berasal dari benchmark lama.
- Ukuran AAB dan unduhan per ABI sudah diukur ulang pada AAB bertanda tangan 1.0.0 (60.012.711 byte, unduhan arm64 sekitar 16,1 MB). Ukuran di perangkat lain atau setelah pembaruan bisa berbeda.
- Jenis akun Play Console (organisasi atau dibuat sebelum 13 November 2023). Belum ada bukti dari Detail akun, tetapi Production tayang tanpa uji tertutup, jadi syarat itu tidak menghalangi rilis ini (R-20).
- Perilaku canvas dan streaming di perangkat fisik. Sudah dijalankan di emulator (alur dari Home sampai Riwayat pada gabungan semua branch, dua bahasa), belum di HP. Skenario gangguan (panggilan masuk, penyimpanan penuh, proses dimatikan) belum dicoba.
- Kualitas suara hasil streaming pada ucapan nyata. Tes otomatis memakai sinyal sintetis dan menunjukkan selisih level p95 sekitar 5,7 dB pada jendela Sherpa; perlu didengar langsung.

## Informasi yang perlu dilengkapi

1. Bukti jenis dan tanggal pembuatan akun Play Console tidak lagi menghalangi rilis. Tetap berguna untuk catatan, bila pemilik akun mau memberikannya.
2. Bentuk pengumpulan tugas yang diminta dosen (tautan listing saja, atau ditambah repo atau laporan).
3. Perangkat Android yang tersedia untuk uji (model dan versi Android).
4. Status pedagang (trader) di Play Console. Banner meminta deklarasi karena distribusi mencakup negara EU, dan tombolnya nonaktif untuk akun yang diundang, jadi pemilik akun yang harus mengisi (R-19).
5. Kunci rilis (keystore) sudah dibuat pemilik akun (sertifikat unggah berlaku sampai 2051). Cadangan keystore di luar repo tetap perlu dipastikan (D-046).
6. Status pedagang (R-19) dan hasil rollout: unduhan, ulasan, serta Android vitals. Datanya belum terisi, jadi tidak bisa dinilai. Email dan nomor kontak developer sudah diisi di Console (tidak dicatat di repo).

## Aturan pembaruan status

Perbarui tabel ini setelah ada bukti yang dapat diperiksa: issue GitHub, PR, commit, hasil build, hasil uji perangkat, atau keputusan. Jangan tandai pekerjaan selesai hanya karena acceptance criteria telah ditulis.
