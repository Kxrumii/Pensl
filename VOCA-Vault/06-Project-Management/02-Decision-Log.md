---
title: "Decision Log VOCA"
type: decision-log
status: active
updated: 2026-12-18
tags: [voca, decisions, governance]
---

# Decision Log VOCA

Kembali ke [[README|Beranda VOCA]].

Catat setiap keputusan produk/teknis yang memiliki dampak lintas dokumen. Status `OPEN` berarti belum diputuskan; `PROPOSED` berarti ada rekomendasi namun belum disetujui; `ACCEPTED` berarti sudah disepakati; `IMPLEMENTED` berarti sudah ada di kode tetapi belum diuji di perangkat; `VALIDATED` berarti telah dibuktikan dengan implementasi/pengujian; `SUPERSEDED` berarti digantikan keputusan lain dan dicatat satu baris dengan alasannya.

## Redesign yang disepakati pada 17 Desember 2026

Semua baris dalam bagian ini berstatus **ACCEPTED** sebagai keputusan produk. Belum ada validasi implementasi redesign. Penetapan versi hanya berlaku jika disebutkan. [[01-Product/03-Redesign-Ruang-Latihan|Peta redesign]] menghubungkan rincian, alternatif dan contoh penggunaan.

| ID | Keputusan | Alasan dan dampak |
|---|---|---|
| D-018 | Ruang latihan modular untuk presentasi, pidato, menyanyi, voice acting, dubbing dan aktivitas vokal lain. Rilis bertahap, v1 terbit di Production dahulu | Kombinasi alat dapat dipakai lintas aktivitas. Cakupan lama khusus presentasi dan jadwal awal perlu ditinjau |
| D-019 | Hybrid Home dengan akses project terakhir, project baru dan preset | Pengguna baru memperoleh panduan, pengguna lama dapat langsung melanjutkan |
| D-020 | Dukung beberapa layout secara bertahap, mulai dari Grid Canvas di HP | Pisahkan perilaku alat dari penempatan. Split dan Freeform menyusul. Bentuk Adaptive masih terbuka |
| D-021 | Multipage dengan satu layar per halaman | Tambah ruang tanpa memaksa materi terlalu kecil atau menggulir seluruh workspace |
| D-022 | Linked Tool pada beberapa halaman | Timer yang sama dapat dikendalikan dari setiap tampilan tanpa menggandakan hitungan |
| D-023 | Configurable Sync sesuai jenis alat | Satu file PDF dapat mengikuti slide bersama atau mempertahankan halaman referensi sendiri |
| D-024 | Preset tersedia di Home dan langsung di canvas | Buat project dari Home atau terapkan susunan pada halaman aktif |
| D-025 | Smart Replace sebagai default serta Apply as New sebagai pilihan | Pertahankan alat dan materi yang cocok atau mulai dari konfigurasi awal preset |
| D-026 | Interaksi langsung, Layout Lock dan Practice Mode | Alat dapat langsung dipakai, susunan dapat dikunci, editor dapat disembunyikan |
| D-027 | Alat mandiri dengan Session Controller opsional | Pisahkan tampilan latihan, jalannya sesi dan perekaman |
| D-028 | Project → Session → Take serta History global | Sesi tanpa rekaman dan beberapa take per sesi dapat ditinjau. Rekam cepat tetap dapat diakses |
| D-029 | Hybrid Storage dan Media Library per project | Copy atau Link sesuai materi. Pisahkan sumber file dari tampilan |
| D-030 | Opsi A untuk v1, Record Studio terpisah. Opsi C jangka panjang, Studio sebagai workspace khusus yang dapat dikustomisasi | Gunakan kembali fondasi rekam dan pemrosesan yang sudah ada. Modularisasi Studio dapat dilakukan setelah canvas matang |

Rincian ada di [[01-Product/04-Canvas-Halaman-dan-Preset]], [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi]], [[01-Product/05-Sesi-Rekaman-dan-Studio]] dan [[02-Architecture/06-Project-dan-Media-Library]]. Lihat [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] untuk batas v1, risiko dan skenario penerimaan.

## Keputusan proyek dan rilis

| ID | Keputusan | Status | Alasan dan dampak |
|---|---|---|---|
| D-010 | VOCA wajib live di Google Play Production | ACCEPTED | Bukan sekadar menghasilkan `.aab`. Entri aplikasi sudah dibuat di Play Console oleh akun kampus |
| D-012 | Tenggat publikasi 8 Januari 2027 | ACCEPTED | Menggantikan asumsi 10–12 minggu. Review Google tidak bisa dijamin, jadi sisakan cadangan |
| D-013 | `applicationId` = `app.project.kel2`, namespace tetap `id.voca.audio` | IMPLEMENTED | Package name dikunci saat unggahan pertama ke aplikasi yang sudah ada di Console |
| D-016 | Akun Play: organisasi atau dibuat sebelum 13 Nov 2023, syarat 12 tester × 14 hari tidak berlaku | ACCEPTED | Bukti dari Detail akun belum dicatat. Akun kami hanya diundang untuk merilis dan tidak bisa membuat aplikasi baru |
| D-017 | Satu issue, satu branch `issue/<nomor>-<deskripsi>`, satu PR langsung ke `main`, Squash and Merge setelah review | ACCEPTED | Tanpa `develop`. Detail di [[03-Execution/04-Git-Workflow-dan-Standar-Kode]] |
| D-009 | Semua data pengguna dikecualikan dari cloud backup dan device transfer | IMPLEMENTED | `android:allowBackup="false"` serta `backup_rules.xml` dan `data_extraction_rules.xml` mengecualikan semua domain. Uji backup dan restore belum dilakukan |
| D-014 | `minSdk 26`, `compileSdk` dan `targetSdk` 36 | IMPLEMENTED | Sesuai target API Play |
| D-031 | Batas v1: canvas ringkas ditambah build pengaman | ACCEPTED | Build pengaman (aplikasi yang ada dengan perbaikan) lebih dulu ke Play. Canvas menyusul. Bila canvas terlambat, ia menjadi v1.1. Lihat [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] |
| D-032 | Syarat tugas UAS: aplikasi memiliki CRUD dan dirilis di Google Play | ACCEPTED | Tidak ada demo, tidak ada kriteria perangkat uji minimum, dan tidak ada rubrik tambahan yang diketahui. Jalur kritis adalah rilis, canvas adalah nilai tambah |
| D-033 | Fitur peredam derau dinamai "Peredam Noise" | ACCEPTED | Tidak memakai "AI" atau "Model AI" di UI, listing atau dokumen publik. Fiturnya neural network yang berjalan di perangkat. Dokumen teknis tetap boleh menyebut model neural network |
| D-034 | Dukung Indonesia dan English, mengikuti bahasa sistem | ACCEPTED | `values/` untuk English (bahasa default), `values-in/` untuk Indonesia, `localeConfig` ditambahkan. Indonesia dibuat eksplisit di `values-in/` (qualifier `in`, bukan `id`) karena resource tanpa qualifier kalah oleh `values-en` pada perangkat berbahasa English, sehingga locale aplikasi Indonesia tidak terpakai. Terbukti di emulator. Tidak ada pemilih bahasa di dalam aplikasi pada v1. Teks yang tersimpan di database disimpan sebagai kunci atau diterjemahkan saat ditampilkan |
| D-035 | Repo `Kxrumii/VOCA` dengan riwayat bersih, nomor issue GitHub sebagai acuan backlog, vault di repo sebagai versi kanonis | ACCEPTED | Repo sebelumnya tidak dapat dibersihkan riwayatnya. Tidak ada ID internal `VOCA-xx` |
| D-036 | Studio: guard memori dan `largeHeap` sebagai pengaman, pemrosesan per potongan (streaming) masuk v1.0 | ACCEPTED | Hasil ukur di emulator (batas heap 192 MB): puncak heap 32 sampai 44 byte per sampel. Desain yang memuat seluruh rekaman hanya muat sekitar 1 menit, dan sekitar 3 menit dengan `largeHeap`. Rekaman 10 menit butuh sekitar 0,9 sampai 1,3 GB. Streaming dikerjakan di #27. Bila belum lolos pada 30 Des, build pengaman dengan guard dan `largeHeap` tetap terbit lebih dulu. Hasil #27: DSP saja, GTCRN, dan DPDFNet sudah per potongan dengan puncak heap Java 3 sampai 27 MB untuk rekaman 1 sampai 20 menit. MossFormer2 sementara tetap di jalur lama dengan guard. Detail di [[02-Architecture/04-Spesifikasi-DSP-dan-Peredam-Noise]] |

## Keputusan lama yang tidak berlaku

Keputusan di bawah berasal dari rancangan awal (pelatih presentasi dengan analisis ucapan). Dicatat agar alasan perubahan arah tetap bisa dijelaskan.

| ID | Topik | Status | Alasan |
|---|---|---|---|
| D-001 | Persona utama (mahasiswa presentasi) | OPEN | Produk kini ruang latihan vokal modular (D-018). Persona dibahas ulang setelah v1 |
| D-002 | Pause semantics dan definisi laju bicara | SUPERSEDED | Digantikan Session→Take (D-028). Laju bicara tidak dihitung pada v1 |
| D-003 | Teleprompter atau cue cards | SUPERSEDED | Digantikan alat Text pada canvas (D-027) |
| D-004 | Filler akustik | SUPERSEDED | Analisis ucapan ditunda ke v1.1 atau lebih. Tidak ada klaim filler pada v1 |
| D-005 | Monotone score | SUPERSEDED | Sama dengan D-004 |
| D-006 | WPM fallback | SUPERSEDED | Sama dengan D-004. Tanpa STT tidak ada WPM |
| D-007 | STT, runtime dan model | SUPERSEDED | Ditunda ke v1.1 atau lebih. Tidak ada model STT di build |
| D-008 | Distribusi model | SUPERSEDED | Kini berlaku untuk paket Peredam Noise dan dilacak di issue #10 |
| D-011 | Pembagian tim | SUPERSEDED | Tidak ada pembagian jalur. Pekerjaan dilacak per issue |
| D-015 | Ambang lulus PoC STT | SUPERSEDED | PoC STT tidak dilakukan pada v1 |

## Baseline teknis yang ada di kode

- Android native dengan Kotlin dan Jetpack Compose (Material 3), Room, Media3, DataStore, DI manual lewat `AppContainer`.
- Audio capture lewat `AudioRecord` 48 kHz mono PCM 16-bit ke WAV di `filesDir/recordings/`.
- Data lokal tanpa akun dan tanpa backend. Peredam Noise berjalan di perangkat; satu-satunya akses jaringan adalah mengunduh paketnya.
- Detail ada di [[02-Architecture/02-Tech-Stack-dan-Modul]] dan [[02-Architecture/01-Arsitektur-Core-Audio-dan-Mode]].

## Cara menyetujui keputusan

1. Bahas pertanyaan dan opsi.
2. Ubah status menjadi `ACCEPTED`, tulis keputusan serta alasan.
3. Bila sudah ada di kode tetapi belum diuji, tandai `IMPLEMENTED`. Saat sudah diuji, catat perangkat, versi dependency, data uji, hasil dan evidence lalu ubah menjadi `VALIDATED`.
4. Perbarui dokumen yang terdampak dan cantumkan ID keputusan, misalnya `D-002`.
