---
title: "Eksplorasi Ide: Rekam dan Olah Audio, Efek, Canvas Node, Tema Pensil"
type: exploration
status: draft
updated: 2026-12-20
tags: [voca, ide, eksplorasi, roadmap, dsp, desain, promosi]
---

# Eksplorasi Ide: Rekam dan Olah Audio, Efek, Canvas Node, Tema Pensil

Kembali ke [[README|Beranda VOCA]].

> [!warning] Ini ide, bukan keputusan
> Folder `07-Eksplorasi` menampung ide jangka panjang yang belum tentu dijalankan. Isinya tidak mengubah keputusan apa pun di [[06-Project-Management/02-Decision-Log|Decision Log]] dan tidak menambah pekerjaan ke v1.0. Kalau salah satu bagian dipilih, keputusannya dicatat dulu di Decision Log, baru dokumen terkait diperbarui.

## 1. Ide yang dianalisis

Usulan dari diskusi 20 Desember 2026, setelah kode v1.0 selesai:

1. VOCA bergeser dari "ruang latihan berbicara" menjadi aplikasi **rekam dan olah audio** di HP. Selain Noise Reduction dan filter DSP, ada **efek kreatif** seperti pada plugin reverb untuk DAW (Purpl).
2. Tampilan tetap **canvas**, tapi mengarah ke **node editor**: pengguna menaruh alat di canvas dan mengatur sendiri susunannya. Tidak ada lagi pemisahan mode latihan dan lainnya.
3. Identitas visual bertema **pensil** (garis tangan, kertas), dengan Vocat sebagai contoh rasa.
4. **Video promosi** meniru gaya Purpl: satu scene utuh, teks penjelasan, SFX di banyak titik, tapi yang ditampilkan adalah app di HP.

Tafsiran yang masih perlu dikonfirmasi: kalimat "tidak ada train dan lain halnya lagi" dibaca sebagai "tidak ada mode latihan terpisah; semuanya satu canvas". Kalau maksudnya fitur latihan (teks, PDF, gambar sebagai bahan baca) dibuang, dampaknya jauh lebih besar. Lihat bagian 6 dan 10.

## 2. Rujukan yang diperiksa

Dicek lewat browser pada 20 Desember 2026.

**Fakta (terlihat langsung):**

- Video "purpl: a dangerously pretty plugin" (kanal tinyant): sekitar 375 ribu tayangan dalam sebulan, durasi 7:54, 727 komentar. Komentar yang disematkan pembuat menjelaskan bahwa Purpl adalah plugin efek untuk DAW dengan chorus, doubling, dan reverb jenis shimmer. Seorang penonton menulis bahwa plugin ini gratis; pembuat menyediakan halaman "goodies" untuk pendukung.
- Bentuk videonya: satu layar plugin tetap di atas, kotak dialog bergaya novel visual di bawah dengan label karakter "Ant" yang mengetik kalimat demi kalimat, musik di latar. Ada momen A/B: layar menampilkan tulisan besar "bypassed", lalu "this is purpl on".
- Parameter di UI Purpl diberi nama evokatif dengan keterangan teknis kecil tulisan tangan di bawahnya. Contoh yang terbaca: haze (foggy), bloom (opening), tint (even), shine (bright), breathe (still), burn (cold), space (hall), decay 4.0 s, width 70%, rate 0.40 Hz.
- VoCat di Play Store: aplikasi kosakata (bukan audio), 4,7 bintang dari 8,28 ribu ulasan, 500 ribu+ unduhan, memuat iklan dan pembelian dalam aplikasi. Ikon dan maskotnya kucing garis hitam-putih; screenshot putih bersih dengan garis tipis. Deskripsi tidak menyebut fitur "pensil"; gaya pensilnya ada di tampilan.

**Tidak berhasil diperiksa:** situs tinyantproductions.com gagal dimuat di browser (halaman error, dua kali dicoba). Analisis Purpl di sini berdasarkan video dan komentar, bukan halaman produknya.

**Pelajaran yang berlaku untuk VOCA:**

| Pelajaran | Alasan |
|---|---|
| Keunggulan Purpl ada di identitas visual dan penyajian, bukan daftar fitur. Efeknya (chorus, doubling, shimmer) sudah ada di banyak plugin | Komentar penonton paling banyak membahas tampilan. Perhatian datang dari rasa, bukan spesifikasi |
| Nama kontrol evokatif plus keterangan teknis kecil | Pengguna awam paham "haze" lebih cepat daripada "high-frequency damping", tapi tetap bisa belajar istilah aslinya |
| Narator berkarakter yang "mengetik" penjelasan | Cocok untuk onboarding dan video promosi, dan bisa jadi maskot |
| Demo A/B (bypass vs on) di video | Cara paling jujur menunjukkan efek. Di VOCA sudah selaras dengan perbandingan sebelum dan sesudah Studio |

**Tidak berlaku langsung:** Purpl berjalan di DAW dengan audio real-time di komputer. VOCA berjalan di HP, dan pengolahan Studio saat ini bertahap (offline atau per potongan), bukan real-time.

## 3. Penilaian singkat

> [!note] Pendapat, bukan fakta
> Arah ini menarik dan masuk akal secara teknis, tetapi besar. Bagian yang paling murah dan paling bernilai adalah **efek kreatif di rantai Studio** dan **tema/identitas visual**. Bagian paling mahal dan paling berisiko adalah **node editor bebas dengan kabel** di layar HP.

| Bagian | Nilai | Biaya/risiko | Catatan |
|---|---|---|---|
| Efek kreatif di Studio (reverb, chorus, doubling) | Tinggi | Sedang | Memakai pipeline Studio yang sudah ada |
| Shimmer | Sedang | Tinggi | Butuh pitch shifter berkualitas di jalur umpan balik |
| Rantai efek yang bisa disusun di canvas | Tinggi | Sedang | Mulai dari urutan linear, bukan graf bebas |
| Graf bebas dengan kabel | Sedang | Tinggi | Sulit di layar 6 inci, sulit diuji |
| Tema Pensil | Sedang sampai tinggi | Sedang (biaya aset, bukan kode) | Sistem tema v1.0 sudah siap menampung tema ketiga |
| Video promosi satu scene | Sedang | Rendah sampai sedang | Bisa dikerjakan setelah ada efek yang layak didemokan |
| Membuang fitur latihan | Tidak jelas | Tinggi | Mengubah janji produk di listing v1.0 |

## 4. Analisis per area

### 4.1 Produk dan posisi

- VOCA v1.0 dijual sebagai ruang latihan berbicara dan bersuara (README, [[01-Product/01-Visi-Produk-dan-Diferensiasi]]). Posisi baru, "rekam dan olah suara di HP", bersaing dengan kategori yang lebih ramai: perekam dengan efek, aplikasi karaoke/vokal, dan editor audio. Contoh yang perlu ditinjau lebih dulu: Voloco, BandLab, Dolby On, Moises. **Belum diriset;** daftar ini hanya titik awal.
- Diferensiasi yang sudah dimiliki dan jarang digabung: berjalan sepenuhnya di perangkat, tanpa akun, lima model Noise Reduction yang diunduh sekali, dua bahasa (Indonesia dan English), dan identitas visual yang kuat bila Tema Pensil jadi.
- Tidak ada telemetri di app (tanpa akun, Data Safety "tidak mengumpulkan data"). Artinya keputusan arah harus bersandar pada ulasan Play, uji langsung, dan umpan balik manual. Menambah analytics mengubah kebijakan privasi dan Data Safety, jadi itu keputusan tersendiri.
- Kalau pivot dipilih, janji di listing v1.0 (latihan, teks/PDF/gambar sebagai bahan baca, Practice Review) tidak boleh hilang diam-diam dari pengguna lama. Transisi bertahap lebih aman daripada penggantian sekali jalan.

### 4.2 Efek audio

Rantai DSP sekarang (dari [[02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction]]): high-pass, pre-gain, soft expander, EQ 3 band, de-esser, kompresor, normalisasi LUFS, limiter. Pemrosesan per potongan dalam empat lintasan, dengan Noise Reduction lebih dulu.

Kandidat efek, diurutkan menurut biaya:

| Efek | Cara kerja umum | Biaya | Catatan |
|---|---|---|---|
| Chorus | Delay termodulasi LFO, 2 sampai 3 jalur | Rendah | Aman dimulai dari sini |
| Doubling | Salinan dengan delay dan detune kecil, dipanning | Rendah sampai sedang | Detune lewat delay termodulasi, bukan pitch shifter penuh |
| Delay/echo | Delay dengan umpan balik | Rendah | Memakai ekor, sama seperti reverb |
| Reverb algoritmik | Jaringan delay dan filter (gaya Freeverb/FDN) | Sedang | Ekor panjang, perlu state antar potongan |
| Reverb konvolusi | Konvolusi dengan impulse response | Tinggi | Butuh aset IR beserta lisensinya |
| Shimmer | Reverb dengan pitch +12 semitone di jalur umpan balik | Tinggi | Kualitas bergantung pada pitch shifter |

Yang perlu dipertimbangkan di arsitektur:

1. **Ekor efek memanjangkan keluaran.** Reverb dan delay menghasilkan suara setelah masukan selesai. Pipeline sekarang kemungkinan mengasumsikan panjang keluaran sama dengan masukan (belum dicek di kode). Perlu fase "flush" di akhir.
2. **Urutan.** Efek kreatif ditaruh setelah Noise Reduction (supaya model tidak menganggap efek sebagai derau) dan sebelum normalisasi dan limiter (supaya loudness akhir konsisten).
3. **State antar potongan.** Reverb dan delay membawa state, mirip filter yang sudah membawa state antar potongan.
4. **Pratinjau.** Memutar lewat rantai secara real-time (output saja) masuk akal di HP. **Memonitor suara sendiri saat merekam** lewat efek tidak disarankan: latensi audio Android bervariasi dan jalur latensi rendah tidak terjamin di perangkat murah. Belum diukur di HP pengujian.
5. **Bypass A/B** perlu tombol yang menukar rantai tanpa klik dan tanpa lonjakan level.
6. **Format plugin (VST/AU/CLAP) tidak berlaku di Android.** "Plugin" di sini berarti modul internal VOCA.
7. **Lisensi.** Implementasi sendiri atau pustaka permisif. Audit lisensi sebelum menambah dependency (butuh persetujuan terpisah).
8. **Pengujian.** Efek bisa diuji dengan sinyal sintetis (impuls, sapuan), tetapi kualitas suara tetap harus didengarkan. Catat bedanya, seperti pada hasil uji model Noise Reduction.

### 4.3 Canvas node editor

Tiga bentuk yang bisa dipilih:

| Bentuk | Gambaran | Kelebihan | Kekurangan |
|---|---|---|---|
| A. Rantai berurutan | Kartu efek di canvas, urutan kiri ke kanan, ada bypass dan parameter per kartu | Mudah dipahami, mudah diuji, model data sederhana | Tidak ada cabang paralel |
| B. Graf bebas | Node dengan port dan kabel | Paling fleksibel | Kabel sulit di layar kecil, banyak kasus (siklus, port salah tipe), sulit diverifikasi |
| C. Hibrid | Canvas dengan kartu; urutan ditentukan posisi; kabel opsional untuk cabang | Bisa tumbuh dari A | Dua aturan yang harus dijelaskan |

**Rekomendasi:** mulai dari A, siapkan model data agar bisa naik ke C. B penuh hanya bila ada bukti pengguna membutuhkan cabang paralel.

Kaitan dengan canvas yang sudah ada:

- Workspace v1.0 sudah berupa canvas kartu (Text, PDF, Image, teleprompter). Kartu bahan baca itu bisa tetap hidup sebagai kartu "materi" tanpa port audio. Kartu efek berada di canvas yang sama. Dengan begitu pengguna lama tidak kehilangan apa pun, dan tidak perlu dua canvas.
- Model data: simpan graf (node, port, edge, parameter) per canvas dengan nomor versi. Migrasi Room diperlukan, dan format preset perlu versi supaya preset lama tetap terbaca. Rencana skema ada di [[02-Architecture/03-Skema-Database-dan-Storage]].
- Eksekusi: urutan topologis, buffer antar node, dan kompensasi latensi (pitch shifter dan konvolusi punya latensi). Untuk rantai linear ini nyaris tidak ada.
- Undo/Redo menjadi wajib sebelum canvas bisa diedit bebas (sudah di daftar 1.1).
- Aksesibilitas: canvas yang dirakit dengan gestur butuh alternatif (misalnya daftar urutan efek yang bisa dibaca TalkBack dan diubah dengan tombol naik/turun).

### 4.4 Tema Pensil dan identitas visual

- v1.0 memakai tema Studio dan Paper (D-051). Pemilihan tema dan mode di Settings sudah ada, jadi **menambah tema ketiga murah dari sisi token** (warna, tipografi, bentuk). Biaya sebenarnya ada di aset.
- Yang membuat Purpl dan Vocat terasa khas adalah ilustrasi buatan tangan yang konsisten: ikon, garis pemisah, ornamen, karakter. Garis "pura-pura bergoyang" lewat kode bisa membantu (path dengan jitter acak yang tetap, di-cache), tetapi tidak menggantikan ilustrasi asli. Perkiraan kebutuhan: set ikon sekitar 40, bingkai dan pembagi, ilustrasi kosong dan pembuka, serta maskot.
- Font tulisan tangan hanya untuk label dan judul pendek. Teks bacaan tetap memakai font yang terbaca jelas. Font tulisan tangan melebar dan lebih sulit dibaca pada ukuran font besar; uji pada skala font 2,0. Lisensi font dicek sebelum dibundel.
- Performa: jangan membuat path goyang di setiap frame; hitung sekali. Hindari tekstur kertas layar penuh berbentuk bitmap besar (memori dan overdraw); pakai warna rata dengan sedikit noise yang ringan atau tile kecil. Garis tipis abu-abu perlu dicek kontrasnya.
- Maskot (seperti Nero di Vocat dan Ant di Purpl) bisa menjadi benang merah: ikon, onboarding, empty state, dan narator video. Ini bertemu dengan eksplorasi logo yang sedang berjalan.
- Penamaan kontrol evokatif (seperti haze dan bloom) bisa dicoba tanpa tema baru, misalnya nama alias untuk parameter efek, dengan keterangan teknis di bawahnya. Pastikan teks dua bahasa tetap jelas.

### 4.5 Video promosi

Adaptasi gaya Purpl untuk VOCA:

- **Satu scene:** HP sebagai panggung (frame HP tetap di tengah), kotak dialog narator di bawah, parameter yang disentuh disorot, SFX pendek untuk tiap perubahan.
- **Demo A/B** pada rekaman suara asli: tanpa olahan, Noise Reduction, lalu efek. Audio demo berasal dari ekspor WAV hasil Studio, jadi suaranya jujur dari app.
- **Batasan teknis:** `adb screenrecord` tidak merekam audio. Audio demo dan SFX dimix terpisah (misalnya dengan ffmpeg) lalu dipasang ke rekaman layar. Alternatif render kinetic text di Remotion (plugin sudah terpasang, tapi pemakaiannya perlu disetujui dulu).
- **Musik dan SFX:** buatan sendiri atau lisensi yang jelas. Jangan memakai musik komersial.
- **Durasi:** Purpl 7:54 cocok untuk audiens yang sudah tertarik. Untuk listing Play, video pendek (sekitar 30 sampai 120 detik) biasanya lebih tepat. Syarat video promosi di Play Console perlu diperiksa saat video siap dibuat; belum dicek.
- Video promosi tidak sama dengan video demo FGS untuk deklarasi Play (tujuannya kebijakan, bukan promosi). Keduanya dikerjakan terpisah.

### 4.6 Performa, perangkat, dan kebijakan

- Efek ringan (chorus, doubling, delay) dan reverb algoritmik tidak mengubah profil memori Studio. Noise Reduction tetap pembatas utama (MossFormer2 membutuhkan RAM besar dan masih memakai jalur memuat seluruh rekaman, lihat spesifikasi DSP). Efek baru perlu diukur di HP, bukan emulator: waktu proses per menit rekaman dan suhu pada rekaman panjang.
- Canvas dengan banyak kartu dan animasi menambah beban render. Prinsip yang sama dengan v1.0 berlaku: baca state di draw phase, key stabil pada list, dan perbarui Baseline Profile (rencana 1.0.1).
- Foreground service dan izin tidak bertambah selama efek berjalan di pipeline Studio yang sama. Fitur jaringan baru (misalnya berbagi preset online) akan mengubah privasi dan Data Safety; di luar ide ini.
- Nama aplikasi masih mungkin berganti. Jika posisi produk berubah, nama dan identitas sebaiknya diputuskan bersamaan.

## 5. Penilaian terhadap data yang belum ada

- Belum ada bukti bahwa pengguna sasaran menginginkan efek kreatif. Purpl populer karena tampilannya; itu belum membuktikan permintaan efek di HP.
- Belum ada pengukuran efek di HP pengujian, dan belum ada rekaman uji yang didengarkan.
- Belum jelas siapa yang akan melanjutkan pengembangan setelah tugas UAS dan berapa waktunya (lihat pertanyaan terbuka).

## 6. Dampak pada dokumen dan keputusan yang ada

Bila pivot sebagian atau penuh dipilih, hal berikut perlu ditinjau. Belum ada yang diubah.

| Dokumen/keputusan | Dampak |
|---|---|
| D-030 (Opsi C jangka panjang: Studio sebagai workspace yang bisa dikustomisasi) | Selaras; ide ini bisa menjadi bentuk konkretnya |
| D-020 (layout bertahap, Grid Canvas dulu) | Perlu ditinjau karena node canvas butuh pan, zoom, dan penempatan bebas |
| D-049 (tiga mode proses Studio) | Mode menjadi isi rantai; perlu cara memetakan mode lama ke rantai |
| D-051 (dua tema) | Tema ketiga atau Paper berevolusi menjadi Pensil; keputusan tema perlu diperbarui |
| [[01-Product/01-Visi-Produk-dan-Diferensiasi]], README ("Ruang Latihan Vokal") | Posisi produk berubah; batas klaim perlu ditinjau |
| [[01-Product/02-Scope-v1]] bagian "Di luar v1" | Beberapa butir pindah prioritas (lihat bagian 7) |
| [[01-Product/03-Redesign-Ruang-Latihan]], [[01-Product/04-Canvas-Halaman-dan-Preset]] | Canvas berisi kartu audio selain kartu materi |
| [[02-Architecture/03-Skema-Database-dan-Storage]] | Skema graf dan preset berversi |
| [[02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction]] | Tahap efek, ekor, dan state antar potongan |
| [[99-References/02-Referensi-Desain-Canvas]] | Sudah menyebut Blender Nodes; bisa ditambah Purpl dan Vocat |
| Listing Play, kebijakan privasi, Data Safety | Teks listing berubah; privasi dan Data Safety tidak berubah selama tanpa jaringan dan tanpa analytics |

## 7. Dampak pada roadmap usulan 1.1 sampai 2.0

Roadmap di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]] condong ke latihan. Bila ide ini dipilih, urutannya berubah:

| Butir roadmap | Posisi bila pivot dipilih |
|---|---|
| Smart Replace, Configurable Sync, mode Link (1.1) | Turun prioritas; Undo/Redo tetap wajib dan naik |
| Split dan perpindahan layout (1.2) | Turun; digantikan kebutuhan pan dan zoom |
| Video, audio lanjutan, A-B loop (1.3) | Audio lanjutan dan A-B loop naik (berguna untuk pratinjau efek); video turun |
| Trigger dan Action (1.4) | Ditinjau ulang; bisa tumpang tindih dengan node |
| Freeform, pan, zoom, layer, grouping (1.5) | Naik; fondasi node canvas |
| Perintah suara dan pelacakan naskah (1.6) | Turun |
| Evaluasi node editor (2.0) | Maju; inti arah baru |

## 8. Usulan urutan bertahap (tidak mengikat)

| Tahap | Isi | Syarat lanjut |
|---|---|---|
| 0 | v1.0 live (target 8 Januari 2027), kumpulkan ulasan dan temuan | v1.0 stabil |
| 1 | Satu sampai tiga efek ringan di Studio (chorus, doubling, reverb algoritmik) dengan bypass A/B, diukur di HP | Hasil didengarkan dan dinilai layak, beban waktu dan suhu wajar |
| 2 | Rantai efek sebagai kartu di canvas (bentuk A), termasuk Undo/Redo dan alternatif aksesibilitas | Tahap 1 dipakai dan dimengerti |
| 3 | Tema Pensil dan aset ilustrasi, maskot | Aset tersedia dan kontras serta performa lolos |
| 4 | Video promosi (bisa mulai sejak tahap 1 selesai) | Ada efek yang layak didemokan |
| 5 | Kabel dan cabang paralel (bentuk C) | Ada bukti kebutuhan |

Shimmer ditunda sampai pitch shifter yang baik tersedia. Perubahan posisi produk (judul listing, README) baru dilakukan setelah tahap 1 terbukti diminati.

## 9. Risiko

| Risiko | Dampak | Mitigasi |
|---|---|---|
| Ruang lingkup membengkak setelah v1.0 | Tidak ada rilis kecil yang selesai | Tahapan dengan syarat lanjut; satu tahap per rilis |
| Kualitas efek di HP kurang bagus | Reputasi turun | Dengarkan dulu di HP sebelum klaim; mulai dari efek sederhana |
| Beban render canvas dan animasi | Lag di HP murah | Ukur di HP pengujian, draw phase, Baseline Profile |
| Biaya aset gambar tangan | Tema tidak konsisten | Mulai dari set kecil; hanya label dan ikon utama |
| Font tulisan tangan sulit dibaca | Aksesibilitas turun | Hanya untuk judul dan label pendek; uji skala font 2,0 |
| Node editor rumit di layar kecil | Pengguna tersesat | Mulai dari rantai linear |
| Pengguna lama kehilangan fitur latihan | Ulasan buruk | Pertahankan kartu materi; transisi bertahap |
| Tidak ada telemetri | Keputusan tanpa data | Pakai ulasan, uji manual, dan survei kecil; analytics adalah keputusan terpisah |

## 10. Pertanyaan terbuka

1. Fitur latihan (teks, PDF, gambar sebagai bahan baca, Practice Review) dipertahankan sebagai kartu di canvas, atau dihapus?
2. Siapa yang melanjutkan pengembangan setelah tugas UAS, dan berapa waktu per minggunya?
3. Efek mana yang paling ingin didengar pertama kali? (chorus, doubling, reverb, delay, shimmer)
4. Tema Pensil menjadi tema ketiga, atau menggantikan Paper?
5. Siapa yang membuat ilustrasi dan maskot? (pembuatan sendiri, ilustrator, atau dihasilkan lalu dirapikan)
6. Apakah ada rencana berbagi preset antarpengguna? Itu menambah fitur jaringan dan mengubah privasi.

## 11. Batas verifikasi

- Fakta tentang Purpl berasal dari video dan komentar yang dilihat pada 20 Desember 2026; halaman produk tidak dapat dibuka.
- Fakta tentang VoCat berasal dari halaman Play Store pada tanggal yang sama; fitur "pensil" tidak tertulis di deskripsi, dan penilaian gayanya berdasarkan tampilan ikon dan screenshot.
- Daftar kompetitor, syarat video promosi Play, lisensi font dan pustaka DSP belum diperiksa.
- Estimasi biaya dan urutan adalah pendapat, belum diukur di HP.

## 12. Ide pasca-2.0 untuk graf node

Dicatat pada 24 Desember 2026 saat menetapkan Opsi A (preset multi-node di atas DAG) untuk Pendar (D-089):

- **Opsi B — Siklus / kabel feedback antar-node:** menarik agar alur umpan balik seperti `Reverb → Pitch → Gate → Reverb` atau `Reverb → Chorus` bisa dirakit bebas sebagai kabel di canvas. Tantangan utamanya adalah menjaga kesamaan hasil pratinjau dan ekspor (latensi satu blok vs biaya pemrosesan per sampel) serta pengaman energi supaya umpan balik tidak berosilasi liar.
- **Opsi C — Node Group / Macro Subgraph (seperti Blender Node Group):** membungkus sekelompok node menjadi satu kartu ringkas dengan kenop makro yang bisa dibuka-tutup untuk melihat dan mengedit isi graf di dalamnya. Menarik untuk merapikan graf kompleks di layar HP setelah pengalaman graf dasar 2.0 matang.
