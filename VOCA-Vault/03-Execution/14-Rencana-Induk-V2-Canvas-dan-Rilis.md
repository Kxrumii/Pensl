---
title: Rencana induk V2.0 dari canvas hingga pembaruan VOCA
type: plan
status: draft
updated: 2026-12-24
tags: [voca, v2, roadmap, canvas, ux, audio, rilis]
---

# Rencana induk V2.0 dari canvas hingga pembaruan VOCA

> [!important] Status (disinkronkan 24 Desember 2026 — kandidat `053c75b`)
> Rencana ini menjadi acuan awal kerangka checkpoint 24 Desember 2026. Beberapa rincian lama (Pendar sebagai satu node / `PendarMacro`, pembukaan langsung canvas sesudah rekam tanpa layar ringkas, serta tema lama Studio/Paper) telah digantikan oleh keputusan **D-089 sampai D-092** di [[06-Project-Management/02-Decision-Log]]:
> - **D-089 (IMPLEMENTED):** Preset Pendar memakai Opsi A (graf DAG 11 node yang menampakkan alur ala Purpl termasuk harmoni/pitch, saturasi wet, dan tone), dan node `PENDAR` (ID 35) dipensiunkan sesudah DSP-nya dipindahkan ke `CHORUS`/`SHIMMER`.
> - **D-090 (IMPLEMENTED):** Pengalaman 3 jalur di atas 1 mesin — sesudah rekam masuk layar ringkas Simple Mode dengan tombol buka di Canvas, dan Noise Reduction tampil sebagai node nyata pertama setelah Sumber di canvas.
> - **D-091 (IMPLEMENTED):** Nama tampilan diganti menjadi **Pensl** sejak v2.0.0, tema diganti total menjadi **Kertas & Pensil** (terang) dan **Papan Tulis & Kapur** abu arang (gelap) dengan gaya **Opsi B (ekspresif)** (`SketchStyle.kt`), font **Architects Daughter** (SIL OFL 1.1) + **Instrument Sans** tabular, seluruh ikon UI bergaya sketsa, dan maskot stickman tanpa wajah terpadu (`PenslStickman`) yang menyatu di margin (`GROOVING` di empty state Beranda, `LEANING` di Tampilan, `SITTING_DRAWING` di Tentang) plus ikon launcher/splash tanpa wajah.
> - **D-092 (ACCEPTED):** v2.0.0 tetap dirilis lewat `app.project.kel2` (akun Play Console kampus); pemisahan ke repo turunan dan akun pribadi menyusul sesudah v2.0.0.
>
> Status stabilisasi dan bukti uji kandidat `053c75b` ada di [[03-Execution/16-Rencana-Stabilisasi-Pensl-V2]] dan [[03-Execution/06-Roadmap-V2]].

**Tujuan** — Dari satu layar, pengguna baru bisa mendengar dan menyimpan suara yang disukai. Pengguna berpengalaman bisa membuka setiap efek, menyusun cabang, lalu memakai racikannya pada rekaman lain.

**Arsitektur** — Satu dokumen project menjadi sumber data bagi canvas, daftar, kontrol cepat, dan ekspor. Editor mengubah dokumen lewat perintah yang bisa dibatalkan. Pratinjau dan ekspor memakai hasil perencanaan graf yang sama untuk satu revisi.

**Teknologi** — Kotlin, Jetpack Compose, Material 3, Navigation Compose 2.9.6, Room, DataStore, coroutines, C++17, Oboe, JNI, MediaCodec, LAME dan mesin Noise Reduction yang sudah ada.

**Acuan** — [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]], [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]], [[03-Execution/06-Roadmap-V2]], [[03-Execution/15-Desain-UX-Fase-2|Desain UX Fase 2]], [[06-Project-Management/02-Decision-Log]] (D-070 sampai D-092).

**Baca cepat** — [[#2. Pengalaman yang dituju|Sketsa dan alur pengguna]] · [[#3. Kontrak data dan suara|Penyimpanan dan audio]] · [[#4. Urutan kerja dan kriteria lulus|Tahapan]] · [[#5. Peta implementasi dan pengujian|Peta kode]] · [[#6. Bukti yang dibutuhkan sebelum rilis|Uji penerimaan]]

## 1. Keputusan dan batas kerja

| Sudah dipilih pada 24 Desember 2026 | Implikasi |
|---|---|
| V2 menggantikan V1 melalui listing yang sama | Pertahankan `app.project.kel2`. Rencanakan perubahan nama dan visual di listing tersebut. Gate R memeriksa kesiapan update. |
| Canvas tampil pertama kali saat audio dibuka | Sumber dan keluaran sudah tersambung. Preset langsung terlihat. Tidak ada tes kemampuan atau pilihan mode pada awal penggunaan. |
| Pengguna awam dan berpengalaman memakai project yang sama | Setiap preset bisa dibuka, dipelajari, dan diubah. Berpindah ke daftar atau kontrol detail mempertahankan suara dan pekerjaan. |
| HP dan tablet mendukung portrait serta landscape sejak rancangan pertama | Uji empat kombinasi ini mulai 5a. Perilaku khusus engsel dan posisi setengah terlipat bisa ditunda jika membutuhkan penanganan tersendiri. |

V1 masih tahap awal menurut pemilik produk. Prioritaskan pengalaman V2 tanpa membangun ulang ruang latihan. Tetap uji instalasi lama dengan data karena perangkat pengembangan dan penguji bisa berisi rekaman. D-075 masih tercatat terbuka di dokumen lama. Saat sinkronisasi dokumentasi nanti, catat keputusan update dan revisi urutan layar di spesifikasi. Pemindahan repo, nama baru dan lisensi repo adalah keputusan terpisah.

### Cakupan 2.0

- Rekam, impor audio, ambil audio dari video, terima Share, kelola Library, olah, bandingkan, simpan preset pengguna, ekspor dan konversi batch. Maksimal satu sumber audio per project.
- Pertahankan efek yang sudah ada, termasuk Pendar, kedua algoritma pitch, lima model Noise Reduction (NR) dan preset Studio. Suara dipantau saat playback. Rekaman mikrofon tetap mentah.
- Android mulai API 26, target saat ini 36, `arm64-v8a` dan `x86_64`, mesin 48 kHz, dukungan Indonesia dan Inggris. Tanpa akun, iklan, analytics dan layanan pemrosesan jarak jauh. Fitur dasar bisa dipakai saat instalasi baru tanpa jaringan. Unduhan model atas tindakan pengguna.
- Pertahankan DI manual, Navigation Compose dan perangkat tes yang sudah ada. Tinjau dependency baru secara terpisah jika ternyata dibutuhkan. Tidak ada migrasi framework yang menjadi prasyarat editor.
- Tunda trim, multitrack, editor video, monitoring mikrofon dengan efek, sinkronisasi cloud dan marketplace. Simpan ide freeze, acak parameter, pertukaran berkas preset dan perancang makro bebas untuk evaluasi setelah 2.0. Jangan menambah keluarga DSP sebelum hasil uji menunjukkan kebutuhan.

### Titik awal yang bisa diverifikasi

Baseline `v2/audio-editor` di `00e8f91`. Tahap 0–4b sudah menyediakan mesin, tujuh preset, perekam, Library, Share, ekspor dan converter. Room 4 hanya menyimpan `presetId` dan `nrEnabled` untuk efek. `GraphCodec` mengirim array ke JNI. `AudioEngine` sudah memiliki pengaturan parameter, bypass, meter dan statistik, sementara `EnginePort` aplikasi baru mengekspos sebagian. Manfaatkan semuanya sebelum membuat jalur baru.

Riwayat uji di [[03-Execution/11-Rencana-Implementasi-Tahap-3c-Node-Pendar]] mencatat Pendar 10 menit lulus sebelum perbaikan terakhir. Pengukuran berikutnya hanya 10 detik, dan kombinasi berat terburuk mencatat 80% anggaran dengan satu xrun. Ulangi pengukuran pada kandidat terbaru. Lihat juga [[03-Execution/12-Rencana-Implementasi-Tahap-4-Library-dan-Data]] dan [[03-Execution/13-Rencana-Implementasi-Tahap-4b-Ekspor-dan-Converter]].

## 2. Pengalaman yang dituju

### Tiga perjalanan untuk menilai desain

| Kebutuhan | Langkah pengguna | Bukti bahwa desain bekerja |
|---|---|---|
| Merapikan suara bicara untuk dikirim | Rekam → berhenti → lihat canvas → pilih Natural → dengar Asli dan Hasil → ekspor | Tidak menarik kabel, mengunduh model, atau mengatur LUFS |
| Membuat vokal terasa melayang | Impor → Pendar → putar bagian yang sama → atur Kilau dan Campuran → simpan preset → coba di audio lain | Suara berubah saat kontrol digeser dan pengguna bisa kembali ke setelan awal |
| Meracik efek paralel | Buka preset → sisipkan cabang → Pendar di satu jalur dan EQ di jalur lain → Mix → limiter → simpan → buka ulang | Slot, level, bypass, posisi dan routing bertahan. Seluruh tindakan juga tersedia lewat daftar |

Converter tetap singkat. Share atau Library → Ubah format saja → pilih berkas dan format → jalankan → lihat hasil per berkas. Kegagalan satu berkas tidak membuang antrean lain.

### Layar pertama yang diusulkan

Library tetap menjadi beranda. Utamakan Rekam, Impor dan project terakhir. Saat Library kosong, tawarkan **Coba contoh** dengan satu klip pendek yang hak pakainya jelas. Contoh bisa dicoba tanpa izin mikrofon atau jaringan. Buat salinan project hanya ketika pengguna memilih menyimpan. Bila aset belum tersedia, pertahankan jalur Rekam dan Impor.

Sketsa berikut menggambarkan satu project sesudah memilih Pendar. Nama kontrol masih contoh.

```text
‹  Senandung           Urung  Ulang  ⋮
Gelombang suara              00:12 / 01:24

   Canvas    Daftar             Rapikan

                Sumber
                   │
               Pendar       ← ketuk untuk atur
                   │
               Limiter
                   │
               Keluaran

    ＋ Efek                     Lihat semua
  Tanpa efek   Natural   Pendar   Ruang …
  Bandingkan       ▶ Putar       Ekspor
```

1. **Audio pertama.** Tampilkan Sumber → Keluaran dengan satu kabel dan tombol sisipkan efek. Semua audio tetap terdengar asli sampai pengguna memilih efek. Project lama langsung menampilkan susunan yang tersimpan. Jangan memutar otomatis saat membuka berkas.
2. **Preset.** Tampilkan pilihan yang bisa digeser dekat ibu jari, termasuk Podcast, Voiceover dan Lo-Fi. Sediakan kategori tujuan seperti bicara dan suasana. Saat sedang diputar, pertahankan posisi. Jika perlu analisis, tampilkan progres dan tombol batal, lalu pasang hasil hanya jika pilihan masih sama.
3. **Coba tanpa kehilangan racikan.** Pada graf yang sudah diedit, mencoba preset membuka pratinjau sementara dengan Terapkan dan Batal. Beralih antarcontoh tidak menumpuk riwayat. Terapkan menjadi satu langkah undo. Batal, tombol kembali, atau proses mati sebelum diterapkan tetap menyisakan project semula. Gunakan label Tanpa efek untuk preset internal `asli` yang mengosongkan efek setelah sumber, termasuk NR. Pembanding Asli hanya mengubah apa yang didengar. Saat mencoba preset, tombol ekspor meminta pengguna menerapkan pilihan atau kembali ke racikan semula.
4. **Kontrol.** Ketuk kartu untuk membuka panel bawah berisi tiga kontrol yang paling berguna, bypass, reset dan Detail. Tarik vertikal untuk mengubah nilai, ketuk angka untuk input presisi. Sediakan langkah naik dan turun untuk aksesibilitas. Satu gerakan menjadi satu langkah undo. Panel tidak menutup Play, pembanding, atau nilai yang sedang diubah.
5. **Perluasan.** Tambah efek dari port, kabel, atau tombol global. Tampilkan tujuan sambungan sebelum menerapkan. Sisipkan di kabel secara otomatis. Perintah Buat cabang menghasilkan jalur sejajar dengan Mix yang sudah terhubung dan level awal yang terkendali. Sediakan juga penyambungan manual. Perubahan struktur dapat diurungkan.
6. **Buka ulang.** Usulan awal selalu membuka project baru di canvas. Ingat tampilan terakhir per project setelah pengguna memilih Daftar. Pertahankan posisi, skala dan pilihan saat jendela berubah. Pulihkan posisi playback dalam keadaan jeda sesudah proses dimatikan.

### HP dan tablet dalam dua orientasi

Gunakan lebar **dan tinggi** ruang yang tersedia setelah memperhitungkan bilah sistem, cutout dan keyboard. Tablet dalam split-screen bisa memakai susunan ringkas yang sama dengan HP. Ikuti orientasi sistem sebagai bawaan. Pilihan mengunci orientasi dari Settings masih usulan terpisah.

| Kondisi prototipe | Graf dengan tata letak otomatis | Kontrol dan ruang kerja |
|---|---|---|
| HP portrait | Atas ke bawah | Baris preset dekat ibu jari. Detail muncul dari bawah dan bisa dilipat. |
| HP landscape | Kiri ke kanan jika ruang graf melebar | Ringkas waveform dan toolbar agar masih ada ruang vertikal. Panel kanan bisa ditutup. Saat tinggi terbatas, gulir isi panel dan pertahankan Play serta akses ekspor. |
| Tablet portrait | Vertikal dengan ruang untuk cabang sejajar | Pertahankan canvas sebagai fokus. Tampilkan detail di samping jika muat, atau gunakan panel bawah dengan lebar terbatas. |
| Tablet landscape | Horizontal dengan cabang bertingkat | Canvas dan detail node berdampingan. Jika masih lapang, sediakan palet efek yang bisa dilipat di kiri. Sembunyikan palet lebih dulu saat jendela menyempit. |

Contoh tablet landscape saat memilih Pendar di salah satu cabang

```text
‹ Senandung          Gelombang suara             Urung  Ulang  Ekspor
┌────────────┬──────────────────────────────────┬───────────────────┐
│ Efek       │ Canvas   Daftar        Rapikan   │ Pendar          × │
│ Cari       │          ┌─ Pendar ─┐            │ Kilau      88 %   │
│ Vokal      │ Sumber ──┤          ├─Mix─Out    │ Ruang       8 dtk │
│ Ruang      │          └── EQ ────┘            │ Campuran   50 %   │
│ Modulasi   │ −   100%   +       Lihat semua   │ Detail   Bypass   │
└────────────┴──────────────────────────────────┴───────────────────┘
  Preset    Natural   Pendar   Lo-Fi       ▶ Putar     Bandingkan
```

**Saat berputar atau berpindah ukuran**

- Pisahkan tata letak otomatis dari posisi manual. Graf otomatis boleh berganti arah mengikuti bentuk area kerja utama. Membuka panel atau keyboard tidak membalik arah graf. Setelah node digeser manual, pertahankan koordinatnya sampai pengguna memilih Rapikan. Rotasi tidak mengubah kabel, slot Mix, revisi audio atau riwayat undo.
- Pertahankan node terpilih sebagai titik acuan. Jika tidak ada seleksi, gunakan titik tengah viewport. Pertahankan zoom jika memungkinkan dan geser seperlunya agar fokus tetap terlihat. Kembalikan fokus TalkBack ke aksi yang setara saat panel berpindah.
- Pertahankan tampilan Daftar atau Canvas, parameter yang sudah dikonfirmasi, draf input, pilihan sementara dan posisi scroll. Batalkan hanya kabel yang masih ditarik. Akhiri gerakan kenop pada nilai terakhir yang diterima sebagai satu langkah undo.
- Sesi yang sedang diputar tetap berjalan, sesi jeda tetap jeda. Rotasi tidak memulai ulang rekaman, analisis NR, impor atau ekspor. Jika proses benar-benar mati, gunakan aturan pemulihan project dan pekerjaan yang tersimpan.
- Berlakukan juga di Library, Rekam, Share, Converter, Ekspor dan Settings. Pada layar lebar, batasi lebar formulir dan tampilkan ringkasan di samping daftar jika muat. Saat keyboard terbuka, pastikan kolom aktif, tombol konfirmasi dan kontrol berhenti merekam tetap dapat dijangkau pada layar terkait.

**Batas foldable** — Gunakan perilaku resize dan pemulihan state yang sama saat ukuran jendela berubah. Bila dukungan engsel, dua layar atau posisi setengah terlipat memerlukan API atau layout khusus, tunda ke evaluasi sesudah 2.0. Catat batas pengujian sebelum mengklaim dukungan khusus.

### Aturan interaksi canvas dan daftar

| Situasi | Perilaku yang direncanakan |
|---|---|
| Navigasi satu tangan | Geser ruang kosong untuk pan, cubit atau pakai tombol zoom, pilih Lihat semua untuk memuat seluruh jalur di layar. Rapikan mengubah posisi node dan bisa diurungkan. |
| Salah sentuh | Ketuk kartu membuka kontrol. Geser lewat pegangan kartu untuk memindahkan. Ketuk port asal lalu tujuan sebagai alternatif drag. Sentuhan target minimal 48 dp, termasuk port kecil. |
| Graf panjang | Tata awal vertikal, cabang berdampingan, snap dan zoom terpusat di area kerja. Saat skala terlalu kecil, sederhanakan isi kartu dan tawarkan fokus ke node terpilih. |
| Sambungan keliru | Sorot target yang valid. Tolak siklus, slot terpakai, input berlebih dan NR sesudah efek. Jelaskan tindakan perbaikan dengan teks. Jangan mengandalkan warna. |
| Edit belum lengkap | Tampilkan node lepas sebagai belum terhubung. Saat jalur Sumber–Keluaran putus, tandai suara yang masih diputar sebagai versi terakhir yang valid. Sediakan Sambungkan atau Batalkan. Blokir ekspor ambigu. |
| Daftar pada graf bercabang | Kelompokkan jalur berdasarkan percabangan dan slot Mix. Bacakan asal, tujuan dan level. Naik atau turun hanya di segmen seri yang sah. Untuk berpindah cabang, pilih tujuan dan slot secara eksplisit. Jangan meratakan graf. |
| TalkBack | Urutan fokus mengikuti sinyal. Sediakan Hubungkan, Putuskan, Sisipkan, Bypass, Atur nilai dan Hapus lewat kontrol berlabel. Setelah hapus, arahkan fokus ke tetangga yang masih ada. Jangan membacakan meter tiap frame. |
| Jendela sempit atau font 2× | Dahulukan playback dan tombol penting. Pindahkan aksi sekunder ke menu. Panel detail boleh memenuhi tinggi layar dan dapat digulir. |
| Jendela lebar | Tampilkan panel detail di samping jika ruang cukup. Uji jendela mengambang dari Share dan perubahan ukuran. Jangan mengandalkan kunci portrait untuk menjaga layout. |

### Pendar sebagai pengalaman utama

Gunakan prinsip dari [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]] dan [[07-Eksplorasi/01-Ide-Rekam-dan-Olah-Audio-Efek-Canvas-Node-dan-Tema-Pensil]]. Pertahankan ilustrasi, penamaan dan tata letak sendiri. Pendar tetap satu node dengan umpan balik internal. Presetnya menampilkan Sumber → Pendar → Limiter → Keluaran.

| Kontrol cepat usulan | Parameter mesin | Hal yang perlu didengar |
|---|---|---|
| Kilau | `shimmer` | Nada panjang mulai berkilau tanpa menutupi artikulasi |
| Ruang | `tail` | Ekor makin panjang tanpa penumpukan yang mengganggu |
| Campuran | `mix` | Suara asli tetap mudah dibandingkan |

Detail membuka `drift`, `width`, `bright`, `blend`, `direction`, `interval`, `feed` dan tiga parameter yang sama. Sertakan unit dan penjelasan singkat. Uji satu makro terkurasi yang menggerakkan beberapa parameter, misalnya tingkat gerak chorus dan lebar stereo. Jika hasilnya lebih mudah dipahami, simpan nilai parameter hasilnya dan versi pemetaan. Setelah edit manual, tandai Kustom dan jangan menimpa nilai sampai makro digerakkan lagi.

Kurasi beberapa variasi dari rekaman bicara, nyanyian, instrumen dan nada panjang dengan level yang disamakan. Uji vokal pendek, nada tahan, ekor panjang, arah gabungan, mono dan stereo. Pilih variasi yang mudah dibedakan dalam uji dengar. Kedekatan angka dengan Purpl hanya salah satu referensi.

## 3. Kontrak data dan suara

### Pisahkan hal yang disimpan dan hal yang didengar

| Bagian | Isi | Aturan |
|---|---|---|
| Dokumen project | Versi format, revisi, asset, node ber-ID stabil, parameter bernama, bypass, kabel beserta slot, NR, hasil AutoLevel, asal preset dan versinya | Simpan nilai yang sudah dipakai. Pembaruan preset bawaan tidak mengubah project lama. |
| Tata letak | Mode otomatis atau manual, posisi node, tampilan, zoom dan titik tengah | Terikat ID node. Pan, zoom dan rotasi tidak menghitung ulang audio dan tidak masuk undo audio. |
| Preset pengguna | Graf, parameter, tata letak, kebutuhan model dan resep analisis | Bebas dari audio, jalur berkas, judul project, cache, posisi putar dan hasil pengukuran sumber lama. |
| Sesi editor | Seleksi, gesture, percobaan preset, riwayat undo dan redo | Satu riwayat bersama untuk canvas dan daftar selama sesi. Perubahan baru setelah undo membuang redo. |
| Rencana audio | Sumber PCM yang dipilih, graf valid, revisi, analisis dan permintaan NR yang sudah diselesaikan | Pratinjau dan ekspor menyusun rencana dari revisi yang sama. `GraphCodec` tetap khusus JNI. |

Usulan penyimpanan memakai Room 5 dan dokumen JSON berversi dengan codec eksplisit. Uji codec di JVM sebelum menetapkan pustaka. Simpan draf terpisah dari revisi audio valid. Tulis perubahan final secara transaksional per aksi. Salin isi `FloatArray` saat membentuk snapshot agar undo atau ekspor tidak ikut berubah. Jangan menulis ke Room pada setiap frame. Bila penyimpanan gagal, tandai Belum tersimpan, pertahankan edit di memori, tawarkan coba lagi dan lindungi revisi sebelumnya.

Kontrak Kotlin yang diusulkan untuk membagi tanggung jawab berikut memakai tipe domain baru di aplikasi. `GraphSpec`, `EnginePlan` dan `GraphError` tetap berasal dari mesin.

```kotlin
interface ProjectDocumentStore {
    suspend fun read(projectId: Long): DocumentState
    suspend fun save(projectId: Long, expectedRevision: Long, edit: DocumentEdit): SaveResult
}
interface ProjectCompiler {
    fun compile(document: ProjectDocument): CompileResult
}
interface EditorReducer {
    fun apply(state: EditorState, command: EditorCommand): EditorState
}
interface AudioPlanResolver {
    suspend fun resolve(snapshot: ProjectSnapshot, onProgress: (Float) -> Unit): PlanResult
}
```

- `DocumentState` membedakan siap, belum dimigrasi, versi lebih baru, dan rusak. Dua kondisi terakhir mempertahankan dokumen asli dan menyediakan akses ke sumber audio.
- `SaveResult` membedakan tersimpan, konflik revisi dan gagal I/O. Jangan menimpa revisi yang lebih baru dari pekerjaan asinkron yang terlambat.
- `CompileResult` mengembalikan graf yang bisa dimainkan atau masalah beserta ID node dan slot. Periksa keterjangkauan Sumber–Keluaran, nilai finite, batas parameter dan slot sebelum `GraphValidator`. Node lepas tidak ikut berbunyi dan statusnya terlihat. `EnginePlanner.plan` memisahkan NR sebelum JNI.
- `PlanResult` membedakan siap, perlu model, butuh ruang, dibatalkan dan gagal. `ProjectSnapshot` membekukan revisi, identitas sumber, parameter, model dan hasil analisis. Cache hanya percepatan.
- Untuk preset Studio, jalankan AutoLevel pada sumber efektif saat menerapkan preset. Simpan nilai hasilnya pada project. Saat preset diterapkan ke audio lain, hitung ulang. Jika graf sudah disunting manual, jangan jalankan ulang resep lama secara diam-diam.

### Perbandingan dan ekspor

- **Asli** memainkan sumber sebelum NR dan efek. **Bersih** hanya muncul jika cache NR siap. **Hasil** memainkan seluruh graf. Jika NR mati, cukup Asli dan Hasil. Global bypass hanya melewati graf pada sumber yang sedang dimuat. Sediakan peralihan sumber tersinkron ketika NR aktif.
- Pertahankan posisi dalam frame sumber dan kompensasikan latensi. Jika sumber belum siap, tampilkan status sebelum berganti. Usahakan transisi tanpa klik. Pembanding tidak mengubah dokumen. Tombol ekspor menyebut Hasil, termasuk ketika pengguna sedang mendengarkan Asli.
- Kunci revisi saat pengguna mengonfirmasi ekspor, sebelum pemilih dokumen terbuka. Pertahankan rencana, metadata dan pengaturan sampai selesai atau batal. Jangan membaca ulang project terbaru hanya berdasarkan ID. Lindungi sumber dari penghapusan selama pekerjaan aktif.
- Bandingkan keluaran graf sebelum mastering pada masukan, revisi, titik mulai dan panjang ekor yang sama. Beri tahu pengguna jika loudness, true peak, konversi kanal, resampling atau codec mengubah berkas akhir. Bedakan sumber asli, keluaran mesin 48 kHz, dan salinan berkas tanpa pemrosesan.

## 4. Urutan kerja dan kriteria lulus

Mulai dengan dua pekerjaan yang tidak saling menunggu, yaitu uji rancangan layar (5a) dan integritas project (4c). Validasi alur utuh dengan satu preset di 5b sebelum membangun seluruh panel. Buka penyusunan graf bebas di 5d setelah 5c membuktikan batas mesin. Identitas awal diuji di 5a, lalu seluruh aset dirampungkan di 6. Periksa kelayakan update sejak awal dan periksa kembali kandidat di R.

```text
R awal ── 4c data dan audio ──┐
          5a prototipe UX ────┴─ 5b Pendar ── 5c beban ── 5d graf bebas
                                                              │
R akhir dan 8 rilis ◄── 7 uji terpadu ◄── 6 identitas ◄── 5e preset
```

Gunakan [[03-Execution/06-Roadmap-V2]] sebagai catatan hasil historis. Tahap di bawah adalah paket kerja usulan. Untuk tiap perubahan perilaku, mulai dengan tes yang gagal pada kondisi lama, jalankan kembali setelah implementasi, periksa regresi dan tinjau diff aktual. Catat build, perangkat, sampel, hasil, batas pengujian dan keputusan lanjut. Bila kriteria belum tercapai, perbaiki penyebab atau catat keputusan perubahan cakupan secara eksplisit.

### R awal · Pastikan jalur pembaruan

- [ ] Cocokkan listing, akses pemilik, persetujuan tim, jejak signing, versi tertinggi yang pernah digunakan dan dukungan perangkat dengan `app/build.gradle.kts`. Verifikasi akses tanpa mencatat credential atau mengubah konfigurasi.
- [ ] Siapkan skenario instalasi bersih dan update dari V1 dengan data sintetis di lingkungan uji terisolasi. Bedakan pasangan build uji bertanda tangan sama dari bukti pembaruan melalui Play. Lindungi instalasi yang berisi rekaman pribadi.
- [ ] Buat inventaris data yang dibawa dan yang dihapus sesuai D-070 dan D-086. Rekaman mentah dan take, judul dan pilihan efek yang tersedia dibawa. Halaman latihan, naskah, lampiran, marker, catatan, penilaian dan hasil Studio lama akan hilang. Sediakan penjelasan sebelum pembersihan bagi instalasi yang memiliki data lama dan rincian di catatan rilis.

**Lulus** bila jalur update dapat diuji tanpa menghapus aplikasi lama, atau kendala akses tercatat sebagai penghambat rilis. Perancangan UX tetap dapat berjalan.

### 4c.1 · Project yang dapat dibuka kembali

- [ ] Tambah pengujian migrasi dari skema 1, 2, 3 dan 4 ke 5, termasuk dua take dengan berkas sama, judul kosong, model berbeda dari default, model tidak dikenal, dan database kosong.
- [ ] Buat dokumen berversi dan penyimpanan revisi. Gunakan jalur langsung 3→5 agar `recording_sessions.appliedDenoiserModelId` terbaca sebelum tabel dihapus. Gunakan 1→2→3→5 dan 2→3→5 untuk skema lama. Uji pemilihan jalur Room yang sebenarnya. Jangan mengubah schema JSON lama.
- [ ] Untuk 4→5, jika NR aktif dan ID sudah hilang, simpan status perlu memilih model. Untuk V1, petakan nama enum lama ke ID stabil, catat setelan yang perlu diasumsikan dan minta pilihan jika model tidak dikenal. Jangan menjanjikan bahwa hasil Studio lama bisa direkonstruksi persis.
- [ ] Validasi relasi dan keberadaan WAV mentah sebelum membersihkan berkas turunan. Jalankan pembersihan sesudah transaksi berhasil dan inventaris telah diperiksa. Uji berhenti paksa, kegagalan I/O dan pengulangan. Tahan pembersihan terkait bila sumber mentah hilang.
- [ ] Uji buat, ubah nama, duplikat, buka ulang dan hapus. Duplikat memiliki dokumen independen. Berkas bersama tetap tersedia selama masih dirujuk.

**Lulus** bila checksum setiap rekaman mentah yang valid tetap sama, setiap take terpetakan sekali, pembersihan bisa dilanjutkan, dan perubahan pada duplikat tidak mengubah project asal.

### 4c.2 · NR, A/B dan ekspor konsisten

- [ ] Uji project GTCRN yang dibuka setelah default diubah ke DPDFNet8. Uji model dihapus, checksum berubah, unduhan dibatalkan, cache dibuang dan proses diputus saat restore.
- [ ] Simpan ID stabil, identitas versi atau hash model, wet mix dan attenuation. Gunakan katalog saat membentuk indeks di batas mesin. Default hanya dipakai untuk pilihan baru. Tawarkan unduh, ganti secara eksplisit atau dengar sumber. Jangan mengubah pilihan tersimpan saat model gagal dimuat. Preset bawaan yang tidak mengatur NR mempertahankan pilihan NR project, kecuali Tanpa efek. Saat preset pengguna membawa model berbeda, tampilkan perubahan sebelum Terapkan.
- [ ] Tandai NR sebagai pembersih ucapan offline di awal graf. Pada masukan stereo jelaskan bahwa proses saat ini merangkum L dan R menjadi mono. Tawarkan dengar hasil dan batal sebelum menerapkannya. Uji dua kanal berbeda dan sinyal berlawanan fase.
- [ ] Satukan resolver preview dan ekspor. Uji pengukuran AutoLevel, pemilihan model, A/B di tengah lagu, perubahan preset saat pemilih file terbuka dan pemulihan setelah proses mati. Jika revisi ekspor tidak bisa dipulihkan, minta pengguna memulai ulang dengan jelas.
- [ ] Tambahkan pembatalan dan progres pada analisis panjang. Bila backend hanya bisa berhenti sesudah inferensi, tampilkan status dan buang hasil terlambat. Tentukan pekerjaan mana yang diteruskan di latar dan mana yang dijeda dengan aman.

**Lulus** bila model tidak berganti diam-diam, Asli benar-benar memakai sumber awal dan ekspor memakai revisi yang dikonfirmasi, termasuk saat pengaturan global berubah.

### 4c.3 · Berkas panjang, impor dan pemulihan

- [ ] Hitung kebutuhan ruang tiap tahap dari ukuran sumber, frame × kanal × 4 byte untuk cache float, hasil analisis, NR, master dan salinan tujuan yang hidup bersamaan. Satu jam stereo 48 kHz membutuhkan sekitar 1,38 GB hanya untuk satu cache. Untuk durasi tak diketahui, pantau byte dan frame selama proses serta tegakkan batas 3 jam pengolahan. Pertahankan akses salinan rekaman asli yang lebih panjang.
- [ ] Untuk impor video, uji ekstraksi track audio ke wadah yang bisa dibuka kembali. Bandingkan durasi, sinkronisasi awal, jumlah kanal dan hasil decode setelah cache dibuang. Jika belum didukung, tolak dengan alasan atau tawarkan penyimpanan video utuh dengan ukuran dan pilihan eksplisit. Pertahankan kompatibilitas berkas impor lama.
- [ ] Catat pekerjaan impor dan ekspor yang belum selesai. Uji pembatalan sebelum dan sesudah pemindahan berkas serta transaksi database. Pemulihan hanya membersihkan berkas sementara yang dikenal. Lindungi cache aktif dari pembersihan manual, startup dan pruning.
- [ ] Uji dokumen tujuan lama, akses URI kedaluwarsa, media dilepas, storage penuh dan proses mati saat menyalin. Gunakan foreground service ekspor yang ada untuk salinan panjang bila sesuai. Jangan menghapus dokumen lama karena sebuah operasi gagal.
- [ ] Uji Share kedua saat merekam, mengolah NR atau menyusun batch. Beri pilihan sebelum mengganti pekerjaan. Tampilkan nama berkas gagal dan jumlah berkas ditolak termasuk di atas 100. Pulihkan metadata antrean yang terputus dan minta pilih ulang bila akses sudah hilang.

**Lulus** bila setelah restart setiap operasi selesai, bisa dilanjutkan, atau punya alasan gagal dan jalur pemulihan yang jelas. Tidak ada project sukses dengan berkas hilang atau berkas setengah jadi yang dilaporkan berhasil.

### 5a · Prototipe canvas pada HP dan tablet

- [ ] Buat dua variasi dengan canvas sebagai tampilan pertama. A memakai baris preset tetap di bawah graf. B memakai panel preset yang bisa diperluas dari bawah atau samping. A menghemat langkah, B menyediakan lebih banyak ruang untuk bantuan dan kontrol. Gunakan A sebagai titik awal.
- [ ] Prototipekan empat kombinasi perangkat dan orientasi di bagian 2. Ukur sisa ruang canvas saat panel terbuka, dengan font 2× dan keyboard. Tentukan kapan detail bisa berdampingan serta kapan palet perlu dilipat. Uji tepat di kedua sisi setiap batas ukuran yang dipilih.
- [ ] Tampilkan empat kondisi dalam tiap variasi, yaitu sumber baru, Pendar, rantai Studio panjang dan dua cabang. Uji apakah Sumber, Keluaran, preset, putar dan ekspor bisa ditemukan tanpa zoom. Uji panel terbuka dengan satu tangan.
- [ ] Uji tugas pertama dan kedua di bagian 2 tanpa menjelaskan node. Catat ketukan salah, waktu hingga mendengar perubahan, penggunaan bantuan dan kemampuan kembali ke suara awal. Gunakan prototipe bersuara untuk menilai respons audio.
- [ ] Tetapkan ukuran kartu, ruang untuk waveform, posisi kontrol, bahasa instruksi dan perilaku tombol kembali dari hasil uji. Uji guratan pensil terang dan gelap sebelum membuat satu set aset penuh.

**Lulus** bila pada keempat kombinasi pengguna baru dapat mendengar perubahan dan membatalkannya tanpa menyambung kabel atau memutar perangkat ke orientasi lain. Jika gagal, perbaiki penempatan atau bahasa interaksi sambil menjaga canvas tetap terlihat.

### 5b · Satu alur utuh dengan Pendar

- [ ] Uji pembuatan ulang Activity saat putar dan jeda. Saat ini `ProjectScreen` memanggil `viewModel.onStop()` lewat `onDispose` dan `ON_STOP`. `PlaybackController.onStop()` menjeda lalu melepas output. Pisahkan perubahan konfigurasi dari meninggalkan editor atau masuk latar. Pertahankan sesi mesin pada ViewModel project selama rotasi. Tetap jeda ketika fokus audio hilang atau headphone dicabut.
- [ ] Lepas kunci portrait dan suppression terkait di manifest saat mengimplementasikan dukungan dua orientasi. Uji semua layar dalam kedua orientasi. Pastikan perubahan ukuran tidak membuat instance mesin kedua atau memicu pekerjaan ganda.

- [ ] Uji buka audio → pilih Pendar → atur Kilau → bandingkan → undo → redo → simpan → buka ulang → ekspor. Uji juga preset Tanpa efek dan satu preset Studio yang memakai AutoLevel.
- [ ] Render kartu dan kabel dari dokumen yang sama dengan daftar. Implementasikan panel cepat, tampilan detail, tombol bypass dan nilai presisi. Pertahankan tujuh preset saat transisi.
- [ ] Kirim parameter selama gesture lewat `setParam` dan bypass lewat `setNodeBypass`. Gunakan `setGraph` untuk perubahan struktur. Serialisasikan kontrol, gabungkan nilai per node dan parameter ketika antrean penuh, pastikan nilai terakhir diterima atau tampilkan kegagalan. Abaikan balasan revisi usang.
- [ ] Jalankan pemuatan sumber dan I/O di luar thread UI. Pisahkan pembaruan meter serta playhead dari state struktur graf. Uji seek saat jeda, perpindahan latar, akhir sumber dan ekor efek. Tampilkan bahwa ekor masih terdengar.

**Lulus** bila satu gesture menghasilkan satu undo, ekspor sesuai kondisi sesudah redo, rotasi tidak memutus playback atau memulai sesi yang dijeda, serta tidak ada klik yang terdengar saat parameter atau bypass diganti.

### 5c · Batas mesin sebelum graf bebas

- [ ] Profilkan build release yang dioptimalkan pada Infinix X6871 dan satu perangkat fisik lebih lemah jika tersedia. Catat versi OS, route audio, buffer, kondisi daya, suhu, rata-rata dan puncak callback, xrun, underrun dan respons UI. Pisahkan hasil emulator.
- [ ] Ulangi D-084 untuk setiap preset bawaan selama **10 menit, tanpa xrun setelah detik pertama dan rata-rata callback di bawah 70% anggaran**. Sertakan Pendar terbaru. Ulangi skenario berisiko dengan layar aktif sambil pan, zoom, geser kenop dan ganti graf.
- [ ] Bandingkan dua Pendar, dua Shimmer HQ dua arah, Pitch HQ dengan Shimmer, graf panjang ringan dan pergantian graf berat saat crossfade. Ukur biaya berdasarkan instans aktif, jalur, mode dan tumpang tindih. Catat juga graf di bawah batas dua node yang tetap gagal.
- [ ] Pertahankan batas dua node berat sementara. Tambahkan pemeriksaan kombinasi berdasarkan hasil ukur, termasuk batas total node, kabel, latensi dan memori. Samakan validasi Kotlin dan native bila batas struktural berubah. Jangan menetapkan angka maksimum baru dari asumsi.
- [ ] Saat risiko tinggi, tunjukkan node penyebab, tawarkan bypass atau pilihan algoritma ringan, dan pertahankan graf terakhir yang stabil. Beri akses untuk membuka dan menyederhanakan project berat. Jangan mengganti algoritma atau kualitas ekspor otomatis.

**Lulus** bila preset lolos D-084 pada perangkat acuan dan graf yang terbukti bermasalah tidak lagi diterima tanpa penanganan. Catat keterbatasan perangkat yang belum diuji.

### 5d · Penyusunan bebas dengan fungsi setara di daftar

- [ ] Buat tes perintah sisipkan, putuskan, hapus, pindah, duplikasi node efek, buat cabang, sambungkan ke slot Mix, rapikan dan pulihkan. Terapkan aturan Sumber dan Keluaran tunggal, NR tunggal langsung sesudah Sumber dan umpan balik hanya di dalam node.
- [ ] Gunakan satu reducer untuk aksi di daftar dan canvas. Uji graf seri, paralel, cabang bertingkat, node lepas, kabel ganda, siklus, parameter tak valid dan ID tujuan yang hilang sesudah undo. Menghapus node bercabang menampilkan dampak sebelum menyambung ulang.
- [ ] Tambahkan pan, zoom, snap, hit testing port, ketuk dua port, drag kabel, Lihat semua dan Rapikan. Bedakan pindah node dari pan. Uji hasil transformasi koordinat saat zoom dan setelah jendela diubah.
- [ ] Uji portrait → landscape → portrait pada graf otomatis dan manual. Bandingkan ID, kabel, slot, koordinat manual, status undo dan parameter sebelum serta sesudah. Ulangi saat panel node dan keyboard sedang terbuka.
- [ ] Implementasikan daftar berlabel jalur dan slot. Jalankan seluruh tugas peracikan paralel dengan TalkBack tanpa gesture khusus canvas. Uji scroll, pemulihan fokus, 2× font, perubahan tema, jeda aplikasi, dan edit saat playback.
- [ ] Simpan draf graf yang belum lengkap secara terpisah. Buka ulang draf dengan status jelas dan opsi kembali ke revisi valid. Uji proses mati di tengah penyambungan dan ketika autosave gagal.

**Lulus** bila aksi yang setara menghasilkan graf dan audio yang sama dari kedua tampilan. Graf tidak valid tidak menyebabkan crash, audio mendadak hilang, atau ekspor versi yang salah.

### 5e · Preset pengguna dan jalur ekspor cepat

- [ ] Implementasikan simpan sebagai preset, terapkan, perbarui dengan konfirmasi, ganti nama, duplikasi dan hapus. Lindungi preset bawaan. Perubahan preset tidak merambat ke project yang sudah memakainya.
- [ ] Uji memuat preset bercabang pada sumber baru. Verifikasi pemetaan ID, slot, posisi, model yang belum tersedia, versi tak dikenal dan hasil AutoLevel baru. Pastikan preset tidak menyertakan rekaman pribadi.
- [ ] Buat ekspor ringkas dengan pilihan tujuan penggunaan dan ringkasan format nyata. Pertahankan panel detail untuk codec, bitrate, channel, rate, bit depth, informasi dither otomatis, loudness, true peak, metadata dan pola nama. Bedakan preset efek dan preset ekspor di UI.
- [ ] Tawarkan format yang tersedia di perangkat. Uji WAV 16/24/32f, FLAC 16, AAC/M4A, MP3 CBR dan VBR, serta Opus/OGG mulai API 29 bila encoder tersedia. Uji pembatalan, konflik nama dan laporan hasil batch.

**Lulus** bila pengguna dapat menyimpan racikan, menggunakannya lagi tanpa audio lama, lalu mengekspor tanpa membuka pengaturan teknis. Pengguna berpengalaman tetap bisa mengubah parameter ekspor.

### 6 · Brand, ilustrasi dan bahasa

- [ ] Bandingkan kandidat nama, logo dan peran maskot pada ikon kecil, Library, Pendar dan listing. Pemilik produk memilih nama sebelum mengunci aset. Pertahankan ID aplikasi.
- [ ] Kembangkan sistem visual pensil dengan palet terang dan gelap, tipografi baca yang jelas dan tulisan tangan terbatas pada judul atau label. Buat ikon keluarga efek, port aktif, kabel, kartu, meter, empty state dan ilustrasi Pendar yang orisinal.
- [ ] Pertahankan angka, unit, gelombang, skala dan indikator clipping yang presisi. Bedakan status aktif, bypass, sibuk dan gagal melalui bentuk dan teks. Simpan geometri dekoratif yang stabil agar tidak dibuat ulang setiap frame. Hormati reduced motion.
- [ ] Periksa semua layar, notifikasi, izin, proses rekaman dan error dalam bahasa Indonesia serta Inggris. Beri penjelasan sehari-hari dengan nama teknis di Detail. Tinjau istilah yang ambigu seperti Asli, Hasil, Bersih dan sumber.
- [ ] Uji kontras, keterbacaan di luar ruangan, font 2×, biaya gambar saat playback, lisensi font, sumber sampel dan hak penggunaan ilustrasi.

**Lulus** bila identitas dikenali di ukuran ikon dan editor, pengguna dapat membaca parameter serta status tanpa mengandalkan warna, dan uji audio 5c tetap lolos dengan visual lengkap.

### 7 · Uji terpadu dan perbaikan

- [ ] Jalankan matriks di bagian 6 pada kandidat yang sama. Ulangi setelah perubahan yang menyentuh audio, data, antarmuka dan packaging.
- [ ] Tinjau seluruh temuan terbuka Tahap 4 dan 4b. Sertakan antrean seek, waktu putar ekor, indikator rekam aktif di Library, kegagalan rekam yang terlewat, beban thread utama dan komponen sisa V1. Putuskan penggunaan `:spike`, `:dsp` dan FileProvider dari bukti pemakaian. Jangan menghapus acuan tes atau eksperimen yang masih dibutuhkan.
- [ ] Review independen atas migrasi, penyimpanan dokumen, callback native, alur Share dan paritas preview dengan ekspor. Periksa diff dari baseline, file baru dan pengujian. Bedakan hasil mesin, hasil dengar dan masukan pengguna.
- [ ] Catat langkah reproduksi, dampak, hasil sebelum dan sesudah serta risiko sisa. Tahan kandidat jika ada kehilangan data, crash pada alur utama, audio putus berulang pada preset, ekspor salah revisi atau tugas utama tidak dapat diselesaikan dengan aksesibilitas.

**Lulus** bila setiap skenario utama memiliki bukti, semua penghambat ditutup dan pengujian ulang sesuai cakupan perbaikan.

### R akhir dan 8 · Perbarui aplikasi yang sudah ada

- [ ] Periksa `applicationId = "app.project.kel2"`, kompatibilitas signing, `versionName = "2.0.0"` dan `versionCode` lebih tinggi dari versi yang dipakai di Play. Cocokkan persyaratan SDK dan distribusi saat kandidat siap. Jelaskan dampak dukungan 64-bit saja.
- [ ] Perbarui README, status proyek, Decision Log, roadmap, spesifikasi, checklist, privasi, Data Safety, catatan rilis dan listing dua bahasa setelah disetujui. Jelaskan perubahan fitur latihan, retensi video, NR, izin, penyimpanan lokal dan jaringan. Periksa aktivitas jaringan aktual.
- [ ] Lengkapi atribusi LAME, tautan sumber dan instruksi build yang sesuai versi, Oboe, Signalsmith, sherpa-onnx, ONNX Runtime, model, font dan aset. Jika repo berpindah, uji tautan sumber dan lima unduhan model termasuk versi yang diperlukan project lama.
- [ ] Siapkan screenshot dari build final dan video satu adegan menggunakan audio berizin. Tunjukkan suara awal, pilih Pendar, ubah Kilau, lihat satu cabang, bandingkan, lalu ekspor. Samakan level perbandingan agar perbedaan efek dapat dinilai.
- [ ] Sesudah izin publikasi untuk track terkait, uji update nyata melalui track pengujian dan instalasi baru. Periksa migrasi data, buka ulang, rekam, unduhan model, Pendar dan ekspor. Jangan menganggap tes debug lokal cukup untuk membuktikan jalur Play.
- [ ] Sesudah persetujuan produksi, lakukan rilis bertahap. Pantau crash, ANR dan laporan pengguna yang tersedia tanpa menambah analytics aplikasi. Hentikan perluasan jika ada regresi berat. Siapkan perbaikan dengan kode versi lebih tinggi yang dapat membuka database terbaru. Penghentian distribusi tidak memulihkan data yang sudah dihapus.

Rujukan teknis pembaruan diperiksa 24 Desember 2026 di [Android Developers tentang update aplikasi](https://developer.android.com/google/play/app-updates) dan [versioning](https://developer.android.com/studio/publish/versioning). Akses Play Console dan versi tertinggi belum diperiksa dalam perencanaan ini.

## 5. Peta implementasi dan pengujian

Path aplikasi relatif terhadap `app/src/main/java/id/voca/audio/`. Tes JVM mencerminkan package di `app/src/test/java/id/voca/audio/`, tes perangkat di `app/src/androidTest/java/id/voca/audio/`. Nama file baru adalah usulan. Setiap paket dimulai dengan skenario gagal yang tertera, lalu perubahan minimal dan pengujian ulang.

| Paket | Kode yang dituju | Tes awal dan hasil yang diharapkan |
|---|---|---|
| 4c.1 | `core/data/local/{VocaDatabase,VocaEntities,VocaDaos,VocaMigrations}.kt`, `core/data/{ProjectRepository,LegacyCleanup}.kt`. Tambah `core/project/{ProjectDocument,ProjectDocumentCodec,ProjectDocumentStore}.kt` dan schema 5 | `data/VocaMigrationTest.kt` memeriksa 3→5 tetap mengenali GTCRN dan 4→5 tidak menebak model. Tambah `core/project/ProjectDocumentCodecTest.kt` untuk round-trip, versi asing dan data rusak. |
| 4c.2 | `core/audio/{NoiseReductionPort,NoiseReductionRenderer}.kt`, `core/audio/export/{ExportPlanner,ExportJob,ExportPipeline}.kt`, `ui/export/PendingExport.kt`, `ui/project/ProjectViewModel.kt`. Tambah `core/project/{ProjectCompiler,AudioPlanResolver}.kt` | `ProjectViewModelTest`, `PendingExportTest`, `ExportPlannerTest`, `ExportPipelineTest` dan `NoiseReductionRendererTest` memeriksa perubahan default, gagal restore, cache dan ekspor revisi lama. |
| 4c.3 | `core/audio/importer/{AudioImporter,PcmCacheProvider,MediaCodecDecoder}.kt`, `core/audio/export/{ExportCoordinator,ExportService}.kt`, `di/AppContainer.kt`, `ui/convert/ConvertViewModel.kt`, `ui/share/ShareViewModel.kt` | `AudioImporterTest`, `MediaCodecDecoderTest`, `ExportCoordinatorTest`, `ConvertViewModelTest` dan tes pemulihan file setelah proses mati. Verifikasi tidak ada sumber aktif terhapus. |
| 5a–5b | `ui/project/{ProjectScreen,ProjectViewModel,WaveformSeekBar}.kt`, `ui/navigation/VocaNavGraph.kt`, `core/audio/playback/{EnginePort,PlaybackController}.kt`. Tambah `ui/project/editor/{EditorState,EditorReducer,EffectPanel}.kt` | Tambah `ui/project/editor/EditorReducerTest.kt` dan `ui/project/ProjectEditorTest.kt` di perangkat. Uji gesture menjadi satu undo serta antrean penuh di `PlaybackControllerTest`. |
| 5a–5d adaptif | `app/src/main/AndroidManifest.xml`, `MainActivity.kt`, `ui/project/ProjectScreen.kt`. Tambah `ui/project/editor/EditorLayout.kt` untuk aturan ukuran dan panel. | Tambah `ui/project/editor/EditorLayoutTest.kt` untuk batas lebar dan tinggi serta `ui/project/ProjectRotationTest.kt` di perangkat untuk kontinuitas sesi dan pemulihan fokus. |
| 5c–5d | `engine/src/main/kotlin/id/voca/engine/{GraphValidator,EnginePlanner,AudioEngine}.kt`, `engine/src/main/cpp/graph/graph_desc.cpp`. Tambah `ui/project/editor/{GraphCanvas,GraphLayout,GraphList}.kt` | `GraphValidatorTest`, `EngineDeviceTest`, tes graf native, dan tes baru `GraphLayoutTest` serta `GraphAccessibilityTest` untuk perintah setara dan slot yang sama. |
| 5e–6 | `core/preset/EffectPresets.kt`, tambah `core/preset/UserPresetRepository.kt`, `ui/project/ExportSection.kt`, `ui/export/ExportSettingsForm.kt`, `ui/theme/`, `app/src/main/res/values{,-in}/strings.xml` | Tambah `UserPresetRepositoryTest`. Jalankan `EffectPresetsTest`, `ExportSettingsTest`, `StringResourcesParityTest`, `PaletteContrastTest` dan uji visual dua bahasa. |
| 7–8 | `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `ui/settings/{AboutSettingsScreen,LameLicenseDialog}.kt`, `.github/workflows/android-ci.yml`, `docs/` dan vault | Periksa manifest gabungan, alignment native, lisensi, upgrade, tes rilis dan kesesuaian materi dengan fitur yang benar-benar tersedia. |

### Lima kasus utama untuk review

1. V1 punya dua take dan model yang berbeda dari default. Setelah update, kedua take tersedia dan identitas model yang diketahui tetap digunakan (4c.1).
2. Model tidak ada saat project dibuka. Membatalkan dialog atau menutup editor tidak menghapus pilihan NR (4c.2).
3. Pengguna mencoba preset saat analisis sebelumnya selesai terlambat. Hanya permintaan terbaru yang boleh mengganti audio dan satu undo mengembalikan graf awal (5b).
4. Aplikasi dihentikan dengan kabel belum tersambung. Draf dapat dipulihkan dan revisi ekspor tetap jelas (5d).
5. Pengguna mengubah graf saat memilih lokasi ekspor lalu membersihkan cache. Ekspor tidak bergeser ke revisi baru dan dokumen lama tidak terhapus (4c.2–4c.3).

## 6. Bukti yang dibutuhkan sebelum rilis

### Uji kegunaan tanpa analytics

Usulan awal untuk satu putaran uji adalah lima orang yang belum pernah memakai node dan tiga orang yang terbiasa dengan efek audio. Sertakan pengguna TalkBack atau lakukan sesi aksesibilitas tersendiri. Minta mereka menyelesaikan tugas bagian 2 dengan klip yang sama. Catat hasil tiap tugas secara lokal dengan persetujuan peserta. Gunakan hasil sesi kecil ini untuk menemukan hambatan. Permintaan pasar perlu dinilai terpisah.

| Sasaran usulan | Cara mengukur dan keputusan |
|---|---|
| Hasil pertama | Sedikitnya 4 dari 5 pemula mendengar perubahan dalam 30 detik sejak contoh siap diputar, tanpa petunjuk fasilitator. Catat waktu impor secara terpisah. |
| Kontrol pengguna | Sedikitnya 4 dari 5 dapat kembali ke suara awal dan mengekspor Hasil tanpa mengatur kabel. Tanyakan apa yang akan masuk ke file sebelum menekan ekspor. |
| Kedalaman | Ketiga pengguna berpengalaman dapat membuat cabang, mengatur Mix, menyimpan preset dan membukanya kembali. Catat bagian yang memerlukan bantuan. |
| Aksesibilitas | Skenario dasar dan paralel bisa selesai tanpa menyeret objek, dengan label serta fokus yang jelas. Kegagalan langkah inti menghambat rilis. |

Jika sasaran gagal, perbaiki hambatan yang diamati, pertahankan skenario yang sama dan uji ulang. Catat hasil per peserta tanpa identitas pribadi. Jangan melaporkan target ini sebagai hasil pengujian.

### Matriks teknis

| Area | Skenario dan bukti |
|---|---|
| Kompatibilitas | Emulator API 26, 29 dan 36 sesuai citra yang tersedia, HP acuan dan perangkat lebih lemah. Catat versi OS, ABI, encoder, ukuran jendela, dua bahasa, font 1× dan 2×, TalkBack serta reduced motion. |
| HP dan tablet | Mulai dengan contoh jendela 360 × 800 dan 800 × 1280 dp serta kebalikannya. Gunakan ukuran aktual area kerja untuk mengatur layout. Uji juga split-screen, resize berulang dan Share mengambang. Dokumentasikan keempat tampilan, akses kontrol dan urutan fokus. Bedakan bukti emulator tablet dan perangkat fisik. |
| Rotasi saat proses aktif | Putar perangkat saat playback, jeda, rekam, NR, impor, pemilihan tujuan dan ekspor. Periksa kesinambungan posisi serta jumlah sesi, notifikasi dan file. Bandingkan dengan benar-benar meninggalkan editor. Uji dengar dan catat xrun saat rotasi di HP fisik. |
| Audio | Headphone, speaker, Bluetooth jika tersedia, cabut headphone, kehilangan fokus, layar terkunci saat rekam dan ekspor, mode hemat baterai, perangkat hangat. Catat xrun, perubahan route, klik, ekor dan clipping. |
| Paritas | Capture real-time dan render offline dari revisi sama, termasuk cabang dengan latensi, NR dan Pendar. Bandingkan sampel sebelum mastering pada jalur deterministik. Untuk codec lossy, ukur file hasil decode, durasi, level, true peak dan dengarkan di pemutar lain. |
| Ekspor | Periksa file dengan `ffprobe` dan `ffmpeg ebur128`. Target −16, −14 dan −23 LUFS dalam ±0,5 LU pada sampel yang dapat mencapai target. Catat pembatasan gain dan peak. Pastikan WAV 16 ke FLAC 16 tanpa perubahan rate, kanal atau mastering identik sampel dan salinan asli identik byte. |
| Ketahanan | Data V1, pembatalan saat transaksi, dua project satu audio, cache hilang saat ekspor, penyimpanan penuh, 3 jam dan lebih, durasi tak dikenal, batch 1/100/101 berkas, audio rusak dan nama bentrok. |
| Privasi | Uji mode pesawat, izin mikrofon ditolak, unduhan model secara eksplisit, berkas lokal dan Share lintas profil. Pastikan URI internal ditolak dan sumber pengguna tidak dikirim ke server. |

### Pemeriksaan yang direncanakan saat implementasi

Gunakan JUnit 4, fake, coroutines-test, Room migration tests dan Compose UI Test yang sudah terpasang. Contoh pemeriksaan lokal berikut belum dijalankan untuk dokumen ini.

```bash
./gradlew :dsp:test :engine:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:lintDebug :app:assembleDebug :app:compileDebugAndroidTestKotlin :engine:assembleDebugAndroidTest
./gradlew :engine:assembleRelease :app:assembleRelease
./scripts/check_manifest.sh
./scripts/check_sherpa_16kb.sh
```

Ikuti langkah CI untuk tes C++ host biasa, ASan+UBSan, TSan dan `scripts/check_engine_16kb.sh` pada AAR serta APK aktual. Hasil yang dituju adalah nol tes gagal, nol error lint, tidak ada regresi warning tanpa penjelasan, seluruh ABI lolos pemeriksaan dan tidak ada temuan sanitizer. Kompilasi APK tes belum membuktikan tes perangkat lulus. Jalankan instrumentasi di lingkungan uji yang melindungi data dan pisahkan buktinya dari hasil JVM.

### Batas keputusan berikutnya

Pertama tinjau rancangan canvas, perilaku preset sementara, penyimpanan draf dan kebijakan migrasi. Lanjutkan hanya setelah izin implementasi. Sebelum pengembangan tiap paket, turunkan paket tersebut menjadi langkah TDD kecil dengan kasus uji dan review sesuai kode terbaru. Keputusan brand, dependency baru, pemindahan repo, operasi Git dan publikasi mengikuti persetujuan masing-masing.
