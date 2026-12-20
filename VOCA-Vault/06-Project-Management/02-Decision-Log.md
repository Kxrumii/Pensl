---
title: "Decision Log VOCA"
type: decision-log
status: active
updated: 2026-12-20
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
| D-034 | Dukung Indonesia dan English, mengikuti bahasa sistem | ACCEPTED | `values/` untuk English (bahasa default), `values-in/` untuk Indonesia, `localeConfig` ditambahkan. Indonesia dibuat eksplisit di `values-in/` (qualifier `in`, bukan `id`) karena resource tanpa qualifier kalah oleh `values-en` pada perangkat berbahasa English, sehingga locale aplikasi Indonesia tidak terpakai. Terbukti di emulator. Tidak ada pemilih bahasa di dalam aplikasi pada v1. Teks yang tersimpan di database disimpan sebagai kunci atau diterjemahkan saat ditampilkan |
| D-035 | Repo `Kxrumii/VOCA` dengan riwayat bersih, nomor issue GitHub sebagai acuan backlog, vault di repo sebagai versi kanonis | ACCEPTED | Repo sebelumnya tidak dapat dibersihkan riwayatnya. Tidak ada ID internal `VOCA-xx` |
| D-036 | Studio: guard memori dan `largeHeap` sebagai pengaman, pemrosesan per potongan (streaming) masuk v1.0 | ACCEPTED | Hasil ukur di emulator (batas heap 192 MB): puncak heap 32 sampai 44 byte per sampel. Desain yang memuat seluruh rekaman hanya muat sekitar 1 menit, dan sekitar 3 menit dengan `largeHeap`. Rekaman 10 menit butuh sekitar 0,9 sampai 1,3 GB. Streaming dikerjakan di #27. Bila belum lolos pada 30 Des, build pengaman dengan guard dan `largeHeap` tetap terbit lebih dulu. Hasil #27: DSP saja, GTCRN, dan DPDFNet sudah per potongan dengan puncak heap Java 3 sampai 27 MB untuk rekaman 1 sampai 20 menit. MossFormer2 sementara tetap di jalur lama dengan guard. Detail di [[02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction]] |
| D-047 | Fitur peredam derau dinamai "Noise Reduction" di kedua bahasa, dan unduhan modelnya "Noise Reduction models" (bukan "Peredam Noise" atau "paket") | ACCEPTED | Istilah "Peredam Noise" dan "Paket Peredam Noise" terdengar janggal dan tidak lazim. Tetap tidak memakai "AI" atau "Model AI" di UI, listing atau dokumen publik. Kalimat berbahasa Indonesia memakai urutan "model Noise Reduction". Tag Release `models-v1` tidak berubah supaya URL unduhan tetap sama; judulnya diganti terpisah |
| D-052 | MossFormer2 dijelaskan apa adanya di katalog: kuat untuk noise keras, sedangkan untuk ruangan relatif hening DPDFNet lebih bersih. Level masukan model tidak dinaikkan | ACCEPTED | Gain masukan +7,8 sampai +25,9 dB tidak mengubah noise 2–5 kHz di bawah suara (−27,9 dB raw, −28,1 tanpa gain, −28,5 dengan gain besar, relatif ke level suara), sedangkan DPDFNet8 menekan band itu sampai −40,4. Pengukuran dari satu rekaman untuk eksperimen gain dan tujuh rekaman antarmodel, jadi perbandingan model hanya pendekatan dan belum ada uji dengar terstruktur (#58, #59). Rekomendasi model otomatis dari noise floor dan penguatan expander khusus MossFormer2 tidak dikerjakan di v1.0 |

## Keputusan sementara selama pengerjaan (18 Desember 2026)

Diambil saat pengerjaan mandiri dan dicatat di bagian "Keputusan sementara" tiap PR. Kodenya sudah di `main`, tetapi keputusannya berstatus **PROPOSED**: dipilih yang paling konservatif dan mudah dibalik, dan belum disetujui secara terpisah. Tidak ada yang mengubah cakupan v1 atau jadwal.

| ID | Keputusan | PR | Alasan dan cara membalik |
|---|---|---|---|
| D-037 | Kelima model Noise Reduction di-mirror ke GitHub Release `models-v1` (bukan "Latest"), katalog mengarah ke sana | #36 | Tidak bergantung pada tag rilis pihak lain yang bisa berubah. Salinan (sekitar 129 MB) jadi tanggung jawab repo ini. Tag `v1.0.0` tetap belum dibuat |
| D-038 | Peringatan jaringan berbayar juga muncul bila status jaringan tidak terbaca | #36 | Lebih aman bagi pengguna. Bisa dilonggarkan tanpa mengubah data |
| D-039 | MossFormer2 tetap di jalur lama dengan guard memori. Overlap Sherpa 1 detik. Toleransi tes kesetaraan: LUFS 0,5 LU, puncak 0,5 dB, noise floor 1,5 dB, level p95 8 dB | #37 | MossFormer2 butuh RAM 6 GB sehingga tidak bisa diukur di emulator. Overlap 5 detik tidak memperbaiki selisih level dan menambah komputasi sekitar 26% |
| D-048 | Pemrosesan Studio berjalan di foreground service dengan notifikasi progres dan tombol batal. Tipe `mediaProcessing\|dataSync` di manifest (Android 15 ke atas memakai mediaProcessing, di bawahnya dataSync). Hasil sementara ditulis ke `.tmp` lalu di-rename, dan dihapus bila dibatalkan | #46 | Sebelumnya proses jalan di `viewModelScope`. Setelah rekaman berhenti, VOCA yang ditinggal ke browser dibekukan Android sehingga proses 23 menit tidak selesai. Di emulator Android 17, `mediaProcessing` sendirian ditolak dan kombinasi kedua tipe tercatat sebagai `dataSync`, jadi perilaku mediaProcessing belum teruji. Menambah permission `FOREGROUND_SERVICE_MEDIA_PROCESSING` dan `FOREGROUND_SERVICE_DATA_SYNC`, serta deklarasi di Play Console |
| D-040 | State alat disimpan di kolom bertipe, bukan JSON. Halaman terakhir project tidak bisa dihapus. `practice_sessions` tidak menyimpan judul | #38 | Migrasi cukup SQL dan tidak bergantung JSON1 SQLite di API 26 sampai 29. Judul dibentuk di UI supaya mengikuti bahasa perangkat |
| D-041 | Alarm Timer berupa getaran dan tanda merah, tanpa suara. Rekam selalu manual. Sesi dibuat saat Timer atau rekaman pertama dimulai. Layout Lock hanya mengunci tata letak | #39 | Suara alarm bisa terekam mikrofon. Rekam otomatis masuk Configurable Sync di v1.1 |
| D-042 | Quick Record memakai layar rekam Studio dengan sesi baru tanpa project. Riwayat tetap tab bawah. Tab kedua tetap berlabel "Record" | #40 | Tidak menggandakan logika rekam dan analisis. Bisa diganti layar ringan nanti |
| D-043 | Preset halaman bawaan didefinisikan di kode, nama dan deskripsi dirender dari kode per bahasa. Project dari preset memakai nama preset (sesuai bahasa saat dibuat) sebagai judul dan target durasi bawaan preset (5, 2, 3,5, dan 1 menit) | #41 | Tidak ada data baru di database. Angka target perkiraan dan ada di `PagePresets.kt`. Smart Replace dan Merge ditunda ke v1.1 |
| D-044 | Review Sesi membandingkan take terpanjang dengan target. "Pas" bila selisih dalam 5% target atau 5 detik. Pemutar tetap di review per take | #42 | Take yang diulang bukan bagian dari durasi yang sama. Angka toleransi ada di `SessionSummary` |
| D-045 | Riwayat dikelompokkan per tanggal, project jadi filter dan label di kartu. Sesi latihan tampil satu kartu berisi take-nya | #43 | Pengelompokan dua tingkat membuat daftar panjang di layar HP |
| D-046 | Rilis: ikon vector sementara dan splash hijau (#35). Target audiens 13 tahun ke atas, kontak developer lewat halaman Play (#34). `ACCESS_NETWORK_STATE` dan `WAKE_LOCK` dibiarkan (#32). `bundletool` hanya diunduh ke luar repo (#33). Kunci rilis belum ada | #32 sampai #35 | Semuanya bisa diganti di Play Console atau satu berkas. Kunci rilis harus dibuat dan disimpan pemilik akun |
| D-049 | Studio punya tiga mode proses: Noise Reduction + DSP (bawaan), DSP saja, dan Noise Reduction saja. Pada mode terakhir hasil denoise hanya dipotong puncaknya ke ±1,0 lalu ditulis WAV 16-bit, tanpa HPF, gain, expander, EQ, kompresor, normalisasi, dan limiter. Pilihan disimpan lewat penanda `NONE` pada `appliedDspPreset`, bukan kolom baru | #48 (PR #49) | Menjadi alat diagnosis desis MossFormer2 pada suara pelan (perbaikannya belum dikerjakan, menunggu sampel rekaman ruang tenang) sekaligus pilihan pengguna. Tanpa migrasi Room. Di laporan, `inputLufs` disamakan dengan `outputLufs` dan `effectiveExpanderThresholdDb` berisi NaN, dan keduanya tidak ditampilkan. Kontrol DSP manual tetap v1.1 |
| D-050 | Tinggi baris canvas mengikuti font scale (152 dp dikali 1,0 sampai 2,0). Alat disusun ulang dengan tahan lama lalu geser, menu ⋮ tetap jadi cadangan aksesibilitas. Timer dan Stopwatch punya opsi "Mulai bersama rekaman" (default nyala, kolom `timerStartsWithRecording`, Room versi 3). Timer yang tertaut tidak punya opsi ini | #50 (PR #51) | Tinggi tetap memotong kontrol di layar kecil dan font besar. Tidak ada auto-scroll saat geser, jarak jauh memakai menu ⋮. Saat rekaman dimulai, timer yang mengikuti di-reset lalu dijalankan supaya tiap take mulai dari awal |
| D-051 | Identitas visual v1.0 memakai dua tema, Studio (gelap hangat, aksen amber) dan Paper (terang editorial, aksen teal), masing-masing terang dan gelap. Pengguna memilih Mode (System, Light, Dark) dan Tema (Auto, Studio, Paper) di Settings. Auto memakai Paper saat terang dan Studio saat gelap. Dynamic color dimatikan, tanpa color picker bebas. Font dibundel (Space Grotesk, JetBrains Mono, Newsreader, Instrument Sans, lisensi SIL OFL 1.1). Pilihan disimpan di DataStore dan dibaca sebelum layar pertama tampil | #54 (PR #55) | Tema bawaan Material 3 membuat tampilan seperti aplikasi sistem. Kontras empat skema dijaga `PaletteContrastTest` (teks 4,5:1, garis tepi 3:1). Color picker bebas berisiko kontras, aksen terpilih yang sudah diuji menyusul di v1.1. Studio terang dan Paper gelap diturunkan dari token yang sama tanpa mockup sendiri. Bisa dikunci ke satu tema tanpa mengubah data

## Redesign UI/UX v1.0 (19 Desember 2026)

Hasil audit tampilan di HP: Home dan Studio terlalu padat, ada istilah teknis yang tampil ke pengguna, dan tidak ada transisi antarlayar. Semua baris berstatus **ACCEPTED** sebagai keputusan produk dan belum diimplementasikan. Mockup arah visual ada di artifact privat yang dibagikan terpisah. D-042 sebagian digantikan oleh D-053 dan D-054 (tidak ada tab bawah lagi).

| ID | Keputusan | Status | Alasan dan dampak |
|---|---|---|---|
| D-053 | Home berupa hub tanpa navbar dan tanpa scroll. Tombol Rekam dominan, "Lanjutkan latihan" satu kartu, lalu dua baris penuh lebar untuk Latihan dan Riwayat (judul, ringkasan, angka, dan panah). Pengaturan lewat ikon di pojok | ACCEPTED | Satu aksi utama per layar lebih mudah dipahami daripada tiga tombol sejajar. Baris dengan panah dan angka terasa bisa diketuk tanpa dijadikan kartu. Home dihitung dengan query `COUNT` dan satu project terakhir, bukan daftar penuh |
| D-054 | Record satu layar dengan tiga state: Menunggu, Merekam, Selesai. Setelah rekaman, pemutar dan ekspor langsung (M4A atau WAV) ada di layar yang sama, plus tombol "Perbaiki suara". Quick Record polos tanpa alat latihan. Project tetap memakai alat latihan | ACCEPTED | Berkas mentah bisa diekspor tanpa pemrosesan karena ekspor memakai hasil Studio atau berkas mentah. Rekaman sudah otomatis ada di Riwayat, jadi tidak ada tombol "Simpan" tambahan |
| D-055 | "Perbaiki suara" dipisah per tahap dengan default Auto. Pilihan model, mix, dan preset ada di Advanced yang terlipat. Model belum diunduh: unduh inline. Offline atau gagal: jatuh ke "Poles saja". Teks teknis (ID model, Hz, RTF, pesan exception) tidak tampil ke pengguna | ACCEPTED | Pengguna umum tidak perlu memilih model. Kontrol DSP manual tetap v1.1, mengikuti D-049 |
| D-056 | Settings jadi hub empat baris (Tampilan, Noise Reduction, Penyimpanan, Tentang), tiap baris membuka sub-layar singkat. Model Noise Reduction bawaan bisa diubah di sana dan default-nya DPDFNet8 | ACCEPTED | Menghindari scroll panjang. Pemulihan file terputus pindah dari layar Models ke Penyimpanan. Satu kunci DataStore, tanpa migrasi |
| D-057 | Latihan punya pencarian dan filter sudah/belum dilatih seperti pola di Riwayat. Riwayat versi hasil dan import audio ditunda ke v1.1 | ACCEPTED | Pola filter sudah ada di Riwayat dan tanpa perubahan skema. Filter memakai status latihan karena project tidak menyimpan kode preset asalnya. Riwayat versi butuh tabel baru (Room v4), batas jumlah versi, dan UI pager. Import butuh decoder multi-format, resampling, dan pilihan codec yang bisa menambah dependency. Layar Record Selesai dan layar Hasil dibuat supaya nanti bisa menerima sumber lain dan beberapa versi |
| D-058 | Motion memakai token satu berkas (150, 280, 400 ms), menghormati skala animasi sistem, dan memakai API native Compose. Anggaran performa: cold start 1,2 detik atau kurang, jank 5% atau kurang, dan Baseline Profile dengan plugin `androidx.baselineprofile` | ACCEPTED | Transisi menunjukkan hubungan antarlayar dan bisa dibatalkan. Bila profil gagal dibuat atau tidak ada hasil berarti, tidak dipakai dan dicatat apa adanya. Plugin dicatat di Tech Stack |
| D-059 | Ikon launcher sementara memakai aset stok Canva dan tidak boleh ikut rilis. Nama aplikasi dan logo final diputuskan menjelang rilis | IMPLEMENTED | Logo final dibuat sendiri dan sudah menggantikan aset stok di PR #94 (D-065). Mengganti nama murah karena `applicationId` tetap `app.project.kel2` |
| D-060 | Aplikasi dikunci portrait di HP untuk v1.0 (`screenOrientation=portrait` di `MainActivity`). Layout landscape yang benar ditunda ke v1.1. Layar besar di Android 16 mengabaikan kunci ini, jadi layout di sana tetap harus bisa dipakai, tetapi tidak dipoles | IMPLEMENTED | Home menyembunyikan Practice dan History di bawah lipatan dan label di Record terdorong keluar layar saat landscape. Memperbaiki semua layar butuh sekitar 1,5 sampai 2 hari dan berisiko menggeser freeze 31 Desember. Membalik: hapus atribut itu setelah layout landscape diuji. PR #90, diuji di HP dengan rotasi dipaksa landscape |
| D-061 | Menambah page langsung dari Workspace hanya di mode Edit: deret chip page selalu tampil walau baru satu page, dengan chip "Add page" di ujung yang membuka pilihan Page kosong atau preset, lalu page baru langsung terpilih. Mode Latihan tetap bersih | IMPLEMENTED | Sebelumnya page hanya bisa ditambah lewat menu project di Practice. Kontrol tambahan di mode Latihan bertentangan dengan layar Latihan yang sengaja bersih. PR #86, dicoba di HP dengan Page kosong |
| D-062 | Gelombang di pemutar Record dan Practice Review memakai skala dB: puncak dinormalisasi ke persentil ke-98 dengan acuan minimum 0,03 (sekitar -30 dBFS), lantai -36 dB, lengkung 1,5. Practice Review memakai pemutar yang sama dengan Record (gelombang bisa diketuk dan digeser, tombol 10 detik, chip kecepatan). Rekaman hasil pemulihan dihitung sebagai Record di History, tetapi tetap dibuka di Review karena butuh pemutar | IMPLEMENTED | Capture memakai sumber `UNPROCESSED` tanpa AGC, jadi rekaman pelan (puncak sekitar -24 dBFS) dan skala linear membuat bicara dan hening sama pendek. Acuan minimum mencegah take hening tampak seperti bicara (acuan awal 0,001 membuatnya tampak penuh). PR #86, #88, dan #90 |
| D-063 | Cache hasil Noise Reduction (`*_denoised.f32`, sekitar dua kali rekaman asli) dihitung terpisah di Storage sebagai "Processing cache" dan bisa dihapus tanpa menyentuh rekaman. Tombol hapus nonaktif selama ada pemrosesan berjalan, dan pemrosesan berikutnya hanya lebih lama | IMPLEMENTED | Cache ikut terhitung sebagai "Recordings" dan rekaman 23 menit bisa menyimpan cache sekitar 265 MB (4 byte per sampel 48 kHz) tanpa pengguna tahu. Cache sengaja disimpan agar pemrosesan ulang dengan pengaturan lain cepat. PR #90, diuji di HP dengan file cache uji |
| D-064 | Unduhan model membedakan tiga keadaan jaringan: offline (dialog "No connection"), berbayar atau tidak terbaca (peringatan ukuran, D-038), dan tidak berbayar (langsung unduh). Menghapus model minta konfirmasi dengan nama dan ukuran | IMPLEMENTED | Tanpa jaringan sama sekali, dialog data seluler menyesatkan. Model berukuran 0,5 sampai 94 MB sebelumnya terhapus dengan satu ketukan. PR #90, offline dan konfirmasi hapus diuji di HP. Dialog berbayar belum dicoba |
| D-065 | Logo v1.0 berupa piringan hitam yang dilihat miring seperti lubang hitam (cincin cahaya, cakram beralur, titik rekam merah). Digambar sebagai vektor terpisah, tanpa teks, dan dipakai sebagai foreground, monochrome, splash, dan ikon 512 | IMPLEMENTED | Punya dasar benda yang jelas: "hitam" ada di keduanya, lubang hitam menyedot sekitarnya seperti Noise Reduction menyedot noise, titik merah adalah tombol rekam. Dipilih dari empat arah (piringan hitam, burung beo, kodok bersuara, paus bernyanyi) karena paling mudah terbaca di ukuran kecil. Tanpa teks, jadi tidak terpengaruh bila nama aplikasi berubah. Splash memakai latar Studio `#17140F` di mode terang dan gelap. PR #94 |
| D-066 | Transisi antarlayar memakai fade-through (keluar 90 ms, masuk 180 ms setelah jeda 90 ms) untuk semua layar, bukan geser. Layar daftar tidak boleh menampilkan nilai awal palsu: data dimuat dengan nilai awal `null` dan baru ditampilkan setelah sampai, mengikuti pola `HistoryScreen` | IMPLEMENTED | Geser dua layar sekaligus menambah beban komposisi pertama, sedangkan kartu "belum ada project" sempat tampil di Practice (terlihat di rekaman layar 60 fps) karena nilai awal `emptyList()`. Hasil ukur di HP (build debug, 5 kali bolak-balik): kedip hilang, median frame turun dan jank versi lama turun dari 82,8% ke 39,9% (Practice) dan dari 98,2% ke 40,5% (History), sedangkan jank versi Google tidak membaik: Practice 3,37% ke 3,27% dan History 2,99% ke 4,39% (masih di bawah anggaran 5%). Sisanya biaya komposisi pertama dan ditangani lewat Baseline Profile (D-058) di 1.0.1. Mengubah arah geser di D-058. PR #96 |
| D-067 | Lisensi repo belum ditetapkan: tanpa berkas LICENSE dan tanpa badge lisensi sampai kelompok dan kampus sepakat | OPEN | Tanpa lisensi berarti hak cipta penuh ada pada tim dan orang lain tidak boleh memakai ulang. README menulis hal itu apa adanya dan mencantumkan lisensi pihak ketiga (sherpa-onnx, ONNX Runtime, model) |
| D-068 | Nama aplikasi tetap **VOCA** untuk v1.0. Judul listing "VOCA: Rekam & Latihan Suara" tidak berubah, `applicationId` tetap `app.project.kel2` (D-013) | ACCEPTED | Sudah dibicarakan dengan kelompok pada 20 Desember 2026, jadi D-059 (nama menunggu keputusan) selesai. Logo tidak memuat teks (D-065), sehingga tidak ikut berubah. Kalau nanti ganti nama, cukup string `app_name`, teks listing, dan README. Nama di Play Store hanya berubah lewat rilis baru. Jalur Internal testing sudah memakai nama ini |
| D-069 | Production 1.0.0 didistribusikan ke 177 negara/wilayah yang tersedia ditambah "tempat lainnya di dunia", bukan hanya Indonesia | ACCEPTED | Dipilih saat mengisi Play Console pada 20 Desember 2026. Konsekuensi: status pedagang untuk EU harus dideklarasikan pemilik akun (R-19). Daftar negara bisa dipersempit lewat rilis berikutnya |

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
| D-008 | Distribusi model | SUPERSEDED | Kini berlaku untuk model Noise Reduction dan dilacak di issue #10 |
| D-033 | Fitur dinamai "Peredam Noise" | SUPERSEDED | Digantikan D-047, istilahnya menjadi "Noise Reduction" |
| D-011 | Pembagian tim | SUPERSEDED | Tidak ada pembagian jalur. Pekerjaan dilacak per issue |
| D-015 | Ambang lulus PoC STT | SUPERSEDED | PoC STT tidak dilakukan pada v1 |

## Baseline teknis yang ada di kode

- Android native dengan Kotlin dan Jetpack Compose (Material 3), Room, Media3, DataStore, DI manual lewat `AppContainer`.
- Audio capture lewat `AudioRecord` 48 kHz mono PCM 16-bit ke WAV di `filesDir/recordings/`.
- Data lokal tanpa akun dan tanpa backend. Noise Reduction berjalan di perangkat; satu-satunya akses jaringan adalah mengunduh modelnya.
- Detail ada di [[02-Architecture/02-Tech-Stack-dan-Modul]] dan [[02-Architecture/01-Arsitektur-Core-Audio-dan-Mode]].

## Cara menyetujui keputusan

1. Bahas pertanyaan dan opsi.
2. Ubah status menjadi `ACCEPTED`, tulis keputusan serta alasan.
3. Bila sudah ada di kode tetapi belum diuji, tandai `IMPLEMENTED`. Saat sudah diuji, catat perangkat, versi dependency, data uji, hasil dan evidence lalu ubah menjadi `VALIDATED`.
4. Perbarui dokumen yang terdampak dan cantumkan ID keputusan, misalnya `D-002`.
