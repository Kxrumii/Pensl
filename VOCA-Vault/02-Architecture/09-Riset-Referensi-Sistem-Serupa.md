---
title: "Riset referensi sistem serupa untuk mesin audio graf V2"
type: research
status: draft
updated: 2026-12-22
tags: [voca, v2, engine, riset, real-time, oboe]
---

# Riset referensi sistem serupa untuk mesin audio graf V2

Tujuan: mencari sistem yang sudah ada dan praktik yang sudah teruji untuk mesin graf audio real-time di Android, supaya bug dan ketidaksesuaian di Tahap 1 sampai 3 bisa dicegah sejak rencana. Dokumen ini membedakan **yang terbaca langsung dari sumber**, **yang hanya terbaca lewat ringkasan pihak ketiga**, dan **yang belum terverifikasi**. Hasilnya dipakai untuk merevisi [[03-Execution/07-Rencana-Implementasi-Tahap-1-Mesin-Inti]] (lihat bagian "Perubahan pada rencana").

## Ringkasan

- Belum ada sistem terbuka yang bisa dipakai ulang langsung. Satu-satunya graf audio Android dari Google (Patchfield) sudah diarsipkan dan berbasis OpenSL ES. Contoh efek Oboe (FXLab) hanya rantai linear. Rancangan graf V2 tetap dibuat sendiri, tapi pola dasarnya (pesan parameter lock-free, tukar struktur lewat pointer, crossfade saat ganti graf) sama dengan praktik yang dipakai luas.
- Rancangan yang sudah ada di rencana Tahap 1 cocok dengan praktik umum. Ada lima celah yang ditemukan dan sudah dimasukkan ke rencana: pertukaran sumber audio yang masih memakai `shared_ptr`, flush-to-zero yang tidak terjamin di thread render offline, determinisme floating point untuk tes "identik bit", buffer yang tidak adaptif, dan reopen stream saat rute audio berubah.
- Satu keterbatasan desain dicatat sebagai keputusan terbuka: ganti graf lewat crossfade membuang ekor efek lama (reverb, delay) dalam 20 ms.

## Temuan per topik

### 1. Aturan thread audio

Sumber yang terbaca: panduan resmi [Oboe low-latency audio](https://developer.android.com/games/sdk/oboe/low-latency-audio) dan [konvensi real-time LMMS](https://github.com/LMMS/lmms/wiki/Realtime-Conventions). Ringkasan esai Ross Bencina terbaca lewat [mirror](https://hn.jakechampion.name/reader/http://www.rossbencina.com/code/real-time-audio-programming-101-time-waits-for-nothing) dan [catatan kuliah UCSB](https://w2.mat.ucsb.edu/240/A/2017/05/17/realtime.html) (situs aslinya menolak koneksi saat dicoba).

- Di callback: tanpa alokasi atau pembebasan memori, I/O berkas atau jaringan, mutex, sleep, dan komputasi berat sekali jalan. Callback yang terblokir menyebabkan underflow dan glitch.
- Waktu terburuk lebih penting dari rata-rata. Satu callback yang sesekali jauh lebih lambat sudah cukup untuk glitch. Kerja dibagi merata, bukan menumpuk.
- Komunikasi ke thread audio lewat antrean FIFO lock-free. Struktur yang perlu diganti dibuat di thread lain, lalu ditukar dengan pertukaran pointer atomik, dan objek lama dikembalikan ke thread non-real-time untuk dibebaskan (pola LMMS).
- Aturan praktis: bila tidak tahu berapa lama sebuah operasi berjalan, jangan lakukan di callback.

**Cocok dengan rencana:** `SpscQueue` untuk pesan parameter, `pending_` atomik untuk graf, dan antrean pensiun untuk membebaskan graf lama di thread kontrol. Celah: sumber audio belum mengikuti pola yang sama (lihat perubahan #1).

### 2. `shared_ptr` bukan alat yang tepat untuk berbagi objek ke thread audio

Dari [diskusi JUCE](https://forum.juce.com/t/lock-free-shared-ptrs/39240) dan [ceramah ACCU 2022 oleh Timur Doumler](https://accu.org/conf-previous/2022/sessions/a-lock-free-atomic-shared_ptr/session/index.html) (artikel aslinya di timur.audio tidak bisa dibuka; isinya terbaca lewat kutipan sekunder):

- Menyalin atau menetapkan `std::shared_ptr` butuh sinkronisasi hitungan referensi dan di banyak implementasi memakai kunci.
- `std::atomic<std::shared_ptr>` di implementasi yang ada (GCC 12, MSVC) tidak lock-free, dan libc++ memakai mutex. Doumler sendiri menyimpulkan `shared_ptr` pada dasarnya bukan alat yang tepat untuk berbagi objek lintas thread real-time.
- Spinlock bisa aman secara real-time tapi boros CPU dan baterai.

**Dampak:** rencana sudah memakai pointer mentah dan `unique_ptr` untuk graf, tapi `setSource(std::shared_ptr<AudioSource>)` membuat thread audio menyentuh hitungan referensi. Diganti ke pola yang sama dengan graf.

### 3. Mengganti graf saat audio berjalan

- Pola [hot-swap Monolith](https://paulbatchelor.github.io/proj/monolith/wiki/hotswapping): dua struktur, satu aktif dan satu disiapkan di thread lain. Setelah siap, thread audio menukar keduanya. Saat crossfade, keduanya dihitung dan dicampur berdasarkan penghitung. Halaman itu sendiri menyebut crossfade "mengurangi" klik, tidak menghilangkannya sepenuhnya, dan tidak memberi durasi.
- Web Audio API tidak menghaluskan connect/disconnect. Perubahan nilai langsung bisa berbunyi klik, dan saran umum adalah ramp ke nol sebelum memutus ([Mozilla bug](https://bugzilla.mozilla.org/show_bug.cgi?id=1232644), [ulasan ramp](https://alemangui.github.io/ramp-to-value)). Konstanta waktu sekitar 15 ms disebut terasa instan tapi menghilangkan klik, mendukung pilihan 10 ms (parameter) dan 20 ms (graf) di rencana.
- Tracktion Engine membangun ulang graf secara otomatis, tapi [thread JUCE](https://forum.juce.com/t/audio-popping-when-starting-and-stopping-playback/51016) menunjukkan bahwa popping saat mulai/berhenti tetap pernah terjadi setelah penulisan ulang graf, dan thread lain menyebut bagian tersulit adalah mempertahankan buffer latensi saat menukar graf. Tidak ditemukan dokumentasi resmi crossfade antar graf di Tracktion.

**Dampak:** crossfade 20 ms sudah dites di rencana (`swap_graph_has_no_click`). Dua risiko yang belum ditangani: (a) ekor efek dari graf lama terpotong dalam 20 ms karena graf baru mulai dari keadaan kosong, dan (b) buffer kompensasi latensi graf baru mulai kosong, jadi cabang yang ditunda bisa sesaat senyap. Keduanya dicatat sebagai keterbatasan yang terdokumentasi dan dites perilakunya (bukan diabaikan). Opsi perbaikan ada di bagian "Keputusan terbuka".

### 4. Oboe di Android

Dari [panduan Oboe](https://developer.android.com/games/sdk/oboe/low-latency-audio), [catatan disconnect](https://android.googlesource.com/platform/external/oboe/+/f1a5897e/docs/notes/disconnect.md), dan [issue #892](https://github.com/google/oboe/issues/892) (hanya ringkasan hasil pencarian; halaman catatan glitch dan effects ditolak proxy):

- Buffer awal yang dianjurkan 2× burst. Jumlah xrun dibaca lewat `getXRunCount`, dan ukuran buffer dinaikkan bila perlu. Glitch umumnya underrun, dan menambah isi buffer menguranginya dengan harga latensi.
- Saat headphone dicabut atau dipasang, stream terputus: `onErrorBeforeClose`, stop, close, lalu `onErrorAfterClose`. Stream baru dibuka dari `onErrorAfterClose`. Jangan hanya mengandalkan kode galat `DISCONNECTED`; selalu stop dan close. Headphone mendapat `deviceId` baru tiap dipasang, jadi buka ulang tidak boleh mengasumsikan perangkat yang sama.
- Pada Android 10 dan lebih lama (dan beberapa versi Oboe lama), memanggil `getFramesRead()` atau `getTimestamp()` di dalam callback output saat perubahan rute bisa membuat crash.
- Ada laporan glitch berat mode low-latency di satu perangkat (Samsung S20 Ultra) yang hilang pada mode performa None; maintainer mematikan MMAP untuk perangkat itu. Dua sumber ini hanya dari ringkasan sekunder.

**Dampak:** rencana sudah punya buka-ulang otomatis dan buffer 2×. Ditambahkan: buffer adaptif (naikkan saat xrun bertambah), larangan memanggil metode kueri stream di callback (xrun dibaca dari thread kontrol), tes buka-ulang yang mempertahankan posisi putar, dan pencatatan mode performa yang aktif.

### 5. Denormal dan determinisme

- Flush-to-zero di ARM64 adalah bit 24 register FPCR dan berlaku **per thread**. Pustaka audio lain menyetelnya hanya di thread audio dan memulihkannya setelah selesai ([contoh](https://docs.rs/crate/truce-core/0.49.4/source/src/denormal.rs), [WebRTC](https://webrtc.googlesource.com/src/+/main/rtc_base/denormal_disabler.cc)). Diskusi Mozilla mengingatkan bahwa flush perangkat keras bisa menghasilkan hasil tak terduga (`a - b = 0` padahal `a != b`).
- **Dampak (inferensi dari sumber ini, belum diuji):** rencana hanya mengaktifkan FTZ di thread Oboe. Render offline berjalan di thread lain (dispatcher Kotlin) tanpa FTZ, sehingga hasil offline dan real-time bisa berbeda pada nilai sangat kecil dan tes "identik bit" bisa gagal secara acak. Diganti dengan satu pembungkus RAII yang dipakai oleh setiap pemanggil `renderBlock`.
- **Dari pengetahuan umum, bukan dari riset ini:** tes "identik bit antar ukuran blok" bisa gagal karena kompilator menggabungkan perkalian-tambah (FMA) berbeda di badan vektor dan ekor skalar. Dicegah dengan `-ffp-contract=off` dan tanpa `-ffast-math`. Tes membuktikannya, jadi klaim ini diverifikasi di Task 3 sampai 5, bukan dipercaya.

### 6. Sistem terbuka yang diperiksa

| Sistem | Hasil | Relevansi |
|---|---|---|
| [Patchfield](https://github.com/google/patchfield) (Google) | Diarsipkan 9 Jun 2022, "very young project", bukan produk resmi. Graf modul audio di Java + OpenSL ES, callback modul C/C++, float 32-bit non-interleaved, mendukung buffer non-pangkat-dua, adaptasi ukuran buffer. README melaporkan glitch di Galaxy Nexus dan S4, dan Nexus 4 hanya mulus bila service berjalan dengan hak foreground. Mekanisme lock-free graf tidak dijelaskan di README | Bukti bahwa graf audio di Android layak, tapi bukan kode yang bisa dipakai. Pelajaran: ukuran buffer harus fleksibel, dan prioritas proses mempengaruhi stabilitas |
| [Oboe FXLab](https://android.googlesource.com/platform/external/oboe/+/HEAD/apps/fxlab/docs/Dev-Guide.md) | Rantai linear: `DuplexEngine`, `FunctionList` (`std::function` memproses rentang in-place), Kotlin ke native lewat JNI. Panduannya tidak menjelaskan mekanisme parameter tanpa kunci | Referensi gaya efek di Oboe, tapi bukan graf dan tidak menjawab soal thread-safety |
| [miniaudio node graph](https://deepwiki.com/mackron/miniaudio/6-node-graph-system) | Model pull: node punya bus masukan dan keluaran, dibaca dari endpoint lewat `ma_node_graph_read_pcm_frames`. **Kontrak thread untuk attach/detach node tidak terbaca di sumber yang ada** | Kandidat referensi paling dekat untuk perilaku attach/detach. Dibaca langsung di `miniaudio.h` sebelum Task 5 selesai (belum dilakukan) |
| [Tracktion Engine](https://forum.juce.com/t/adc-tracktion-graph-talk/43052) / `tracktion_graph` | Graf lock-free multithread, PDC (kompensasi latensi) diperbaiki di mesin baru. Detail internal tidak terbaca | Konfirmasi arah kompensasi latensi per cabang. Kode sumbernya bisa dibaca bila perlu |
| [libpd + Oboe (Kortholt)](https://github.com/simonnorberg/kortholt), [FAUST faust2api](https://ccrma.stanford.edu/~rmichon/publications/doc/LAC2017-faust2api.pdf) | Hanya terlihat di hasil pencarian, tidak dibuka | Alternatif jika menulis DSP di bahasa lain; tidak dipakai karena D-073 (C++ + Oboe) |

### 7. Pitch shifter dan shimmer

- [Signalsmith Stretch](https://github.com/Signalsmith-Audio/signalsmith-stretch): README menyatakan pergeseran pitch multi-oktaf ditangani, kualitas terbaik untuk time-stretch moderat 0,75× sampai 1,5×, latensi dilaporkan terpisah (`inputLatency` dan `outputLatency`), dan ada preset lebih murah. Blog desainnya (signalsmith-audio.co.uk/writing/2023/stretch-design/) belum dibaca.
- [Makalah DAFx26 paper 05, "Shimmer Reverberation with Nonlinear Feedback Delay Networks"](https://www.dafx.de/paper-archive/2026/papers/DAFx26_paper_05.pdf): membahas lima cara memasukkan operasi nonlinier dan berubah terhadap waktu ke loop umpan balik dengan syarat kekekalan energi dan stabilitas; karya Norilo sebelumnya menjaga stabilitas dengan soft saturation. Isi lengkap belum dibaca.
- **Dampak:** temuan spike (shimmer granular tidak stabil pada feedback 0,38) kemungkinan besar masalah penguatan loop yang tidak dinormalisasi, bukan kelemahan algoritma. Untuk Tahap 3: batasi penguatan loop (pitch shifter dianggap tidak boleh menambah energi), tambahkan soft saturation di jalur umpan balik, dan baca makalah itu sebelum menulis ulang shimmer. Kompensasi latensi Signalsmith harus memakai jumlah `inputLatency + outputLatency`.

## Perubahan pada rencana Tahap 1

Sudah diterapkan di [[03-Execution/07-Rencana-Implementasi-Tahap-1-Mesin-Inti]]:

1. **Sumber audio memakai `unique_ptr` dan pertukaran pointer**, bukan `shared_ptr` (Task 5, 6, 7, 9). Tes `swap_source_while_rendering` di bawah sanitizer.
2. **`ScopedFlushToZero`** (RAII, Task 2) dipakai di setiap pemanggil `renderBlock`: callback Oboe, renderer offline, dan tes host. Tes memastikan nilai denormal menjadi nol dan flag dikembalikan.
3. **Determinisme floating point**: `-ffp-contract=off`, tanpa `-ffast-math` (Task 1), dibuktikan lewat tes ukuran blok (Task 3 sampai 5).
4. **Buffer adaptif dan larangan kueri stream di callback** (Task 9). Xrun dibaca dari thread kontrol. Buffer naik per burst sampai batas 4× burst bila xrun bertambah.
5. **Tes buka-ulang stream** yang mempertahankan posisi putar dan graf (Task 9 dan 10), lewat kait uji `debugForceReopen`.
6. **Keterbatasan ganti graf dites sebagai perilaku yang diketahui** (Task 5): ekor graf lama terpotong dalam 20 ms tanpa klik.

## Keputusan terbuka

- **Ekor efek saat ganti graf.** Opsi: (a) terima keterbatasan di Tahap 1 dan dengarkan di Tahap 3; (b) pisahkan kepemilikan node dari graf terkompilasi supaya node yang id dan tipenya tidak berubah mempertahankan keadaannya. Opsi (b) rumit karena dua graf yang sedang crossfade tidak boleh memajukan node yang sama dua kali. Rekomendasi: (a) dulu, putuskan (b) setelah ada efek ber-ekor panjang yang bisa didengar.
- **Kontrak thread miniaudio** dibaca langsung di `miniaudio.h` sebelum implementasi swap graf di Task 5 dianggap selesai.

## Purpl: alur sinyal dari halaman resminya (23 Desember 2026)

Sumber: [halaman Purpl](https://tinyantproductions.com/purpl), diagram dan keterangan kontrolnya. Klip demonya belum didengarkan dan isi DSP-nya tertutup. Purpl tetap rujukan prinsip saja: nama, gambar, dan tata letaknya tidak disalin.

```mermaid
flowchart LR
  in([input]) --> mix
  in --> s1((+))
  in --> harmoni --> s1
  s1 --> chorus
  in --> s2((+))
  chorus --> s2
  s2 --> reverb
  reverb --> pitch --> gate --> s2
  reverb -- feed --> s1
  chorus --> blend
  reverb --> blend
  blend --> ducking --> saturasi --> tone --> mix --> out([output])
```

Gate shimmer hanya terbuka pada nada yang ditahan, dikendalikan detektor dari input. Tiga mode besar mengubah arah shimmer, kecerahan, dan panjang ekor sekaligus.

| Bagian | Di mesin sekarang |
|---|---|
| Chorus, reverb, doubler, blend, sinyal kering | Ada |
| Ducking sinyal wet | Ada di reverb, delay, shimmer |
| Saturasi hanya di wet | Bisa disusun: node saturasi di cabang wet |
| Harmoni interval tetap | Bisa disusun: Pitch HQ lalu mix |
| Rentang frekuensi wet | Ada di delay dan reverb, belum di chorus dan shimmer |
| Interval shimmer +5, +7, +12 | Belum, shimmer tetap ±12 |
| Shimmer hanya pada nada yang ditahan | Belum |
| Umpan balik reverb ke chorus (feed) | Tidak bisa disusun karena graf tanpa siklus |
| Sedikit kenop besar yang menggerakkan banyak parameter | Belum ada konsepnya |

**Usulan, belum diputuskan:**

1. Satu node gabungan (chorus, reverb, shimmer bergerbang, dan feed di dalamnya) dengan nama sendiri. Graf tetap tanpa siklus.
2. Panel depan per preset: beberapa kenop makro, canvas dibuka bila ingin mengubah susunan.
3. Node dasar tambahan: phaser, flanger, vibrato, EQ parametrik, lebar stereo, lalu bitcrusher dan jenis distorsi lain.


## Purpl: pengukuran dari klip demo (23 Desember 2026)

Empat klip demo resmi (AAC 128 kbps, hanya itu versi yang tersedia) diunduh untuk diukur dan tidak disimpan di repo. Tiap klip berisi frasa asli lalu frasa yang sama lewat Purpl, dan posisi kenop terbaca di videonya. Frasa asli dua klip (vokal dan piano) juga dilewatkan ke chorus + shimmer mesin ini dengan susunan paralel.

| Ukuran | Purpl | Mesin ini |
|---|---|---|
| Level sinyal efek terhadap suara asli | +0,6 sampai +1,7 dB | -8 sampai -10 dB |
| Porsi energi 4 sampai 20 kHz di ekor vokal | -5,8 dB | -25,7 dB |
| Setara RT60 ekor vokal | 8,9 s | 7,8 s |
| Korelasi kiri-kanan sinyal efek | 0,02 | -0,03 |

Panjang dan lebar ekor sebanding, sedangkan level dan kecerahan jauh berbeda. Batasnya: hanya dua klip yang dibandingkan, setelan berupa kata dipetakan dengan perkiraan, gate dan feed belum ada di mesin ini, dan angka ini tidak menilai mana yang lebih enak. Keterangan di bagian sebelumnya bahwa klip demo belum didengarkan tetap berlaku.

Sesudah Tahap 3b, level dan panjang ekor susunan Kilau Senja sudah dekat dengan klip; kecerahan ekor vokal masih di bawahnya. Angkanya ada di [[03-Execution/06-Roadmap-V2]].

## Purpl: pengukuran langsung per kontrol (23 Desember 2026)

Purpl 1.1.0 (CLAP) dijalankan di REAPER 7.86 lewat ReaScript, pada instance terpisah dengan konfigurasi sendiri. Satu file uji (klik, nada pendek, nada panjang A3, nyanyian, instrumen) dirender 25 kali dengan mix 100%, satu kontrol diubah tiap kali. Setelan dasar: `day`, decay 8,0 s, feed 50%, blend 50%, bloom 88%, shine 70%, space 50%, haze 45%, choir 0, breathe 0, burn 0, tint `even`, interval `+12`, rate 0,40 Hz, width 70%. Plugin dan hasil render tidak disimpan di repo.

**Validasi.** Frasa dari dua klip demo dirender dengan setelan yang terbaca di video. Untuk vokal: RT60 8,5 s (klip 8,9), level efek +0,7 dB (klip +1,7), energi 4 sampai 20 kHz di ekor -5,4 dB (klip -5,8), korelasi kiri-kanan 0,02 (klip 0,02). Untuk piano, panjang dan level juga dekat, tetapi ekor klip lebih terang di atas 4 kHz. Penyebabnya belum diketahui.

| Kontrol | Yang terukur |
|---|---|
| `mode` | `day` menaikkan oktaf, `night` menurunkan oktaf, `dusk` keduanya. `off` hasilnya hampir sama dengan `day`, jadi tidak mematikan shimmer |
| `interval` | `+5` dan `+7` memunculkan nada kuart dan kuint yang jelas (sekitar -12 dB dari total) |
| `bloom` | Menakar shimmer. Dari 0 ke 100%, energi 4 sampai 16 kHz saat nyanyian naik dari -41 ke -9 dB. 88% dan 100% hampir sama |
| `shine` | Damping frekuensi tinggi di reverb: RT60 pita 4 sampai 16 kHz 1,6 / 6,6 / 8,2 s pada 0 / 70 / 100% |
| `decay` | Angka di layar kurang lebih sama dengan RT60: 8,0 s terukur 8,6 s, 2,1 s terukur 2,3 s |
| `feed` | RT60 7,8 / 8,6 / 9,8 s pada 0 / 50 / 100%. Warna suara hampir tidak berubah |
| `blend` | 0% (chorus saja) sekitar 5 dB lebih pelan dan hampir tanpa frekuensi tinggi. 100% dekat dengan 50% |
| `haze` | Menakar modulasi chorus |
| `choir` | Menambah suara kuint |
| `breathe` | Ducking: wet turun sekitar 15 dB selama sumber berbunyi, lalu ekornya kembali |
| `burn` | Saturasi: +3 dB dan muncul harmonik baru |
| `tint` | Kemiringan warna: pusat spektrum klik 310 / 490 / 1030 Hz pada warm / even / cold |
| `space` | Ukuran ruang: awal bunyi 3,6 / 7,1 / 9,9 ms. RT60 hampir tetap. Pada 0% lebih terang dan lebih keras |

Sinyal wet Purpl sangat lebar pada semua setelan (korelasi kiri-kanan 0,00 sampai 0,10).

**Terhadap susunan Kilau Senja** pada file uji yang sama, wet saja:

| Ukuran | Purpl | Kilau Senja | Kilau Senja, `holdOnly` 0 |
|---|---|---|---|
| Bunyi olahan mulai muncul | 7 ms | 50 ms | 50 ms |
| RT60 | 8,6 s | 8,6 s | 11,7 s |
| RT60 pita 4 sampai 16 kHz | 6,6 s | 7,2 s | 15,0 s |
| Harmonik genap terhadap ganjil di ekor (sumber -5,2 dB) | +5,7 dB | -4,8 dB | +2,2 dB |
| Pusat spektrum ekor | 1320 Hz | 490 Hz | 1430 Hz |
| Energi 4 sampai 16 kHz saat nyanyian | -9,7 dB | -17,2 dB | -15,1 dB |

Awal yang lambat berasal dari delay line FDN: pada `size` 0,8 yang terpendek sekitar 42 ms, ditambah geseran chorus. Tanpa `holdOnly`, oktaf atas kembali menumpuk di ekor, tetapi frekuensi tingginya bertahan jauh lebih lama daripada Purpl. Angka-angka ini tidak menilai mana yang lebih enak didengar.

## Purpl: pembedahan per modul (23 Desember 2026)

Purpl diukur sebagai kotak hitam: sinyal uji khusus (klik beruntun, klik tunggal, nada murni, nada dengan panjang berbeda) dirender satu modul per satu modul lewat `blend`, `bloom`, `feed`, dan `haze`. Berkas biner tidak dibongkar. Ketentuan di `README.txt` paketnya mengizinkan pemakaian bebas dan melarang penjualan serta penyebaran ulang.

**Chorus** (`blend` 0):

| Ukuran | Purpl | Mesin ini |
|---|---|---|
| Salinan per kanal | 2 penuh dan 1 setengah volume | 2 penuh |
| Telat tengah | sekitar 13, 16, dan 17 ms | 10 ms, dua suara berlawanan fase |
| Ayunan | `haze` 20 / 45 / 100%: ±0,8 / ±1,7 / ±5,5 ms | ±3 ms pada `depthMs` 6 |
| Laju | tiap suara sedikit berbeda, 0,39 sampai 0,45 Hz | satu laju |

Kanal kiri dan kanan berbeda fase. Pada `width` 0 keduanya sama persis.

**Reverb** (`blend` 100%, `bloom` 0):

| Ukuran | Purpl | Mesin ini (`size` 1,0) |
|---|---|---|
| Bunyi pertama | 7 ms, lalu naik bertahap sampai sekitar 150 ms | 51 ms, langsung penuh |
| RT60 4–8 kHz dan 8–16 kHz | 6,5 dan 5,1 s | 7,6 dan 6,4 s |
| Energi di bawah 250 Hz | lebih sedikit | sekitar 3 sampai 4 dB lebih banyak |
| Lebar garis spektrum ekor nada 3 kHz | 13 Hz | 4 Hz |

Menurut diagram resminya, masukan reverb Purpl adalah sinyal asli ditambah chorus. Di susunan kita masukannya hanya chorus.

RT60 per pita pada setelan lain (Terang = `shine`):

| Setelan | 125–250 | 500–1k | 1–2k | 2–4k | 4–8k | 8–16k |
|---|---|---|---|---|---|---|
| decay 8 s, shine 0% | 8,4 | 6,8 | 5,2 | 3,3 | 1,7 | 1,0 |
| decay 8 s, shine 70% | 8,4 | 7,9 | 7,9 | 7,3 | 6,5 | 5,1 |
| decay 8 s, shine 100% | 8,4 | 8,0 | 8,1 | 7,9 | 7,9 | 7,9 |
| decay 2 s, shine 70% | 2,0 | 2,0 | 1,9 | 1,8 | 1,5 | 1,1 |

Level reverb terhadap masukan tidak dikompensasi: energi respons klik +2,7 dB pada decay 8 s dan -1,9 dB pada 2 s.

Ukuran tambahan shimmer (nada 440 Hz, feed 0):

- Oktaf 880 Hz baru muncul sekitar 400 ms sesudah nada mulai dan penuh sekitar 800 ms. Nada 0,15 s tidak memunculkan apa pun.
- Oktaf di atasnya jauh lebih lemah: 1760 Hz -8 sampai -11 dB dan 3520 Hz -15 sampai -19 dB terhadap nada dasar.
- Sebaran frekuensi 880 Hz sekitar 6 Hz (nada dasar 1,2 Hz), dengan denyut 2,6, 4,5, 7,9, dan 15,7 Hz.
- Level oktaf sebanding dengan `bloom` (50% sekitar 3 sampai 5 dB di bawah 88%).

**Shimmer** (`blend` 100%, `bloom` 88%, `feed` 0), nada 440 Hz:

- Purpl: oktaf 880 Hz muncul dalam 1 s dan bertahan setara nada dasarnya (-5 sampai +2 dB), selama nada dan di ekor.
- Purwarupa E: oktaf lebih lemah selama nada (-7 sampai -14 dB), lalu di ekor tumbuh melampaui nada dasar (+7 sampai +12 dB, termasuk 1,7 dan 3,5 kHz). Gerbang yang dibiarkan terbuka di purwarupa membuat oktaf terus menumpuk.
- Ambang gerbang keduanya mirip: nada 0,15 s tidak diberi kilau, 0,45 s sudah. Pada nada 1,2 s kilau Purpl muncul lebih cepat.
- Kilau Purpl tersebar di sekitar oktaf pas, tidak menumpuk di satu frekuensi.

**Usulan, belum diputuskan:** satu node baru dengan nama sendiri yang meniru susunan di atas (chorus tiga suara, reverb dengan pantulan awal dan modulasi, shimmer bergerbang dengan level oktaf yang seimbang), sebagai pengganti rangkaian node umum di susunan Kilau Senja. Hasilnya diharapkan mendekati, bukan sama persis: struktur reverb dan pitch shifter Purpl tidak bisa diketahui dari keluarannya saja.

## Batas riset

- Sebagian besar halaman hanya terbaca lewat hasil pencarian atau ringkasan agen; situs rossbencina.com, timur.audio, dan dua halaman catatan Oboe di googlesource tidak bisa dibuka. Klaim dari sumber sekunder ditandai di atas.
- Tidak ada pengukuran baru. Semua klaim tentang perilaku di Infinix tetap bergantung pada tes Task 10.
- Riset ini tidak menemukan bug spesifik pada kombinasi Oboe 1.11.2 dan Android 16; itu tidak berarti tidak ada.
