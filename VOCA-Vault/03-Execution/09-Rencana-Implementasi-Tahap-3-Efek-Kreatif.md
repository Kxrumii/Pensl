---
title: "Rencana implementasi Tahap 3: efek kreatif"
type: plan
status: draft
updated: 2026-12-23
tags: [voca, v2, tahap-3, efek, dsp, cpp, rencana]
---

# Rencana implementasi Tahap 3: efek kreatif

> **Untuk pekerja agentik:** WAJIB pakai `superpowers:executing-plans` (atau `superpowers:subagent-driven-development`) untuk menjalankan rencana ini task demi task. Langkah memakai kotak centang (`- [ ]`).

**Tujuan:** saturasi, tremolo, filter + LFO, chorus, doubler, delay (ping-pong dan filter umpan balik), reverb FDN, pitch (dua algoritma), dan shimmer berjalan sebagai node di `:engine`, dinilai lewat file WAV, dengan beban CPU terukur di HP uji.

**Arsitektur:** tiap efek jadi satu node C++ dengan blok DSP bersama di `dsp/` (LFO, delay fraksional, filter, FDN, pitch). Parameter baru diduplikasi di `NodeType.kt`. Alat render host (`engine_render`) memakai `renderOffline` yang sama dengan ekspor untuk membuat file dengar di laptop.

**Tech Stack:** C++17, CMake 3.22.1, harness tes host Tahap 1, Kotlin, JUnit 4, Signalsmith Stretch (commit `88061fd`) dan Signalsmith Linear (0.6.6) yang sudah disetujui (D-077), ffmpeg di laptop untuk konversi bahan dengar.

**Spec:** [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]] (bagian 4.3), [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]], [[02-Architecture/08-Hasil-Spike-Mesin-Real-Time]].

Keputusan user (23 Desember 2026): semua efek dikerjakan sekaligus (bukan per gelombang), dinilai lewat WAV dengan bahan suara orang dan musik, dan kedua algoritma pitch dipertahankan sampai dibandingkan.

## Global Constraints

- Semua kerja di branch `v2/audio-editor`. Tanpa issue dan PR. `main` tidak diubah. Commit memakai path eksplisit, tidak pernah menyertakan `AGENTS.md`. Judul commit menyebut apa perubahannya, tanpa kata ganti orang pertama. Komentar dan dokumen berbahasa Indonesia.
- Batasan real-time Tahap 1: tanpa alokasi, kunci, I/O, atau JNI di `process`; alokasi hanya di `prepare`; internal 48 kHz stereo float; blok maksimum 1024 frame; semua parameter lewat `sanitizeParam` dan `SmoothedValue`; `-ffp-contract=off` tanpa `-ffast-math`.
- **Deterministik:** pratinjau sama dengan ekspor. LFO dan generator acak mulai dari keadaan tetap di `reset`; hasil tidak bergantung pada ukuran blok.
- **Umpan balik selalu stabil:** semua loop (delay, reverb, shimmer) gain loop di bawah 1 pada seluruh rentang parameter. Keluaran terbatas, ekor habis, tanpa denormal.
- `tailFrames` maksimum 20 detik (`20 * kSampleRate`).
- Nama node dan parameter bersifat teknis. Nama tampilan, kontrol evokatif, dan nama Purpl tidak dipakai (brand di Tahap 6).
- ABI `arm64-v8a` dan `x86_64`, semua `.so` `0x4000`.
- Tanpa dependency baru di luar Signalsmith yang sudah disetujui. Lisensi MIT ikut disalin.
- Tes di HP: minta izin dulu sebelum `adb install` atau `connectedAndroidTest`; hanya `:engine`. Tes non-audio yang lama butuh pemutaran hening penjaga. Kembalikan pengaturan HP.
- Di luar lingkup: UI, Room, preset bawaan kreatif, saturasi khusus jalur wet, sinkron tempo, pemindahan FFT ke thread lain, ekor yang dipertahankan saat graf diganti (dengar saat canvas ada, Tahap 5), minor Noise Reduction Tahap 2 (sebelum Tahap 4).

## Keputusan rancangan (dapat dikoreksi)

| # | Keputusan | Alasan |
|---|---|---|
| R1 | Tanpa node Split: satu keluaran node boleh disambung ke banyak node | Graf sudah mendukung percabangan |
| R2 | Pitch = dua tipe node: `PITCH` (granular, latensi 0) dan `PITCH_HQ` (Signalsmith, latensi dilaporkan) | Latensi graf dihitung saat kompilasi, tidak boleh berubah karena parameter. Yang kalah tinggal dihapus |
| R3 | Shimmer satu node dengan parameter `algorithm` (0 granular, 1 Signalsmith) | Latensi pitch di dalam loop tidak menggeser sinyal kering |
| R4 | Maksimum 2 node `PITCH_HQ` + `SHIMMER` per graf | Spike: Signalsmith +0,7 ms per instans dengan puncak berduri. Ditinjau setelah diukur |
| R5 | Parameter baru delay ditambahkan di belakang; nilai bawaannya netral | Graf dan tes lama tidak berubah bunyinya |
| R6 | Ducking dan batas frekuensi wet hanya di delay, reverb, dan shimmer | Di situ manfaatnya jelas; efek lain cukup `mix` |

## Review Focus

1. Semua parameter di ekstrem (umpan balik, decay, resonansi, depth maksimum) serta NaN/tak hingga: keluaran terbatas, tanpa NaN, ekor meluruh. Termasuk shimmer pada setelan maksimum selama 30 detik setelah sumber berhenti.
2. Hasil sama untuk blok 1, 64, 480, 1024, dan campuran, di semua node baru termasuk Signalsmith.
3. Parameter digeser saat jalan (waktu delay, pitch, cutoff, size reverb): tanpa klik atau lonjakan.
4. Bypass node berlatensi (`PITCH_HQ`) dan mix kering/basah: sinyal kering tetap sejajar, panjang ekspor tidak terpotong.
5. Tanpa alokasi di `process` pada semua node baru, termasuk Signalsmith saat pitch diubah.

## Struktur berkas

Di `engine/src/main/cpp/`:

| Berkas | Isi |
|---|---|
| `dsp/lfo.h`, `dsp/frac_delay.h`, `dsp/svf.h`, `dsp/duck.h` | osilator sinus/segitiga, delay fraksional, filter TPT, envelope ducking |
| `dsp/fdn_reverb.{h,cpp}` | FDN 8 jalur (Hadamard), dipakai reverb dan shimmer |
| `dsp/granular_pitch.{h,cpp}`, `dsp/stretch_pitch.{h,cpp}` | dua pitch shifter dengan antarmuka sama |
| `third_party/signalsmith-{stretch,linear}/` | disalin dari `:spike` beserta lisensi |
| `graph/nodes/{saturation,tremolo,filter,chorus,doubler,reverb,pitch,shimmer}.cpp` | node baru; `delay.cpp` diperluas |
| `tools/engine_render.cpp` | alat render host (bukan bagian `.so`) |
| `tests/creative_nodes_test.cpp`, `tests/node_contract_test.cpp` | tes perilaku dan tes kontrak bersama |

Kotlin: `NodeType.kt`, `GraphValidator.kt`. Skrip: `scripts/dengar.py`.

## Tabel node

| Node (id) | Parameter: bawaan [min, maks] |
|---|---|
| Saturation (20) | `driveDb` 6 [0, 36], `toneHz` 12000 [1000, 20000], `outputDb` 0 [−24, 12], `mix` 1 [0, 1] |
| Tremolo (21) | `rateHz` 4 [0,1, 20], `depth` 0.5 [0, 1], `shape` 0 [0, 1] (sinus ke persegi halus), `stereoPhase` 0 [0, 1] |
| Filter (22) | `mode` 0 [0, 2] (LP, HP, BP), `cutoffHz` 1200 [20, 20000], `q` 0.707 [0.3, 12], `lfoRateHz` 0.5 [0.01, 20], `lfoDepthOct` 0 [0, 4] |
| Chorus (23) | `rateHz` 0.8 [0.05, 8], `depthMs` 4 [0, 12], `mix` 0.5 [0, 1], `width` 1 [0, 1] |
| Doubler (24) | `delayMs` 25 [5, 60], `detuneCents` 8 [0, 30], `mix` 0.5 [0, 1], `width` 1 [0, 1] |
| Delay (13, diperluas) | `timeMs`, `feedback`, `mix` seperti sekarang, lalu `pingPong` 0 [0, 1], `lowCutHz` 20 [20, 2000], `highCutHz` 20000 [500, 20000], `duck` 0 [0, 1] |
| Reverb (25) | `size` 0.5 [0, 1], `decayS` 2 [0.2, 12], `damping` 0.5 [0, 1], `preDelayMs` 20 [0, 250], `width` 1 [0, 1], `mix` 0.25 [0, 1], `lowCutHz` 20 [20, 2000], `highCutHz` 20000 [500, 20000], `duck` 0 [0, 1] |
| Pitch (26), Pitch HQ (27) | `semitones` 0 [−12, 12], `cents` 0 [−100, 100], `mix` 1 [0, 1] |
| Shimmer (28) | `size` 0.7 [0, 1], `decayS` 4 [0.5, 12], `damping` 0.4 [0, 1], `amount` 0.4 [0, 1], `direction` 0 [0, 2] (naik, turun, keduanya), `mix` 0.35 [0, 1], `algorithm` 0 [0, 1], `duck` 0 [0, 1] |

`lowCutHz` 20 dan `highCutHz` 20000 berarti filter dilewati.

---

### Task 1: Kontrak node baru dan blok DSP dasar

**Files:** Create `tests/node_contract_test.cpp`, `dsp/{lfo,frac_delay,svf,duck}.h`, `tests/dsp_primitives_test.cpp` (tambah).

**Interfaces (Produces):**
- `Lfo { void setRate(float hz); void reset(float phase); float next(); }` (sinus −1..1).
- `FracDelay { void prepare(int maxFrames); void reset(); void write(float); float read(float delayFrames) const; }` (interpolasi linear).
- `Svf { void set(float hz, float q); void reset(); void tick(float x, float& lp, float& bp, float& hp); }` (TPT).
- `Ducker { void reset(); float gain(float dryL, float dryR, float amount); }` (attack 10 ms, release 250 ms).
- `checkNodeContract(int type, ...)` di harness: dipakai tiap task berikutnya dengan menambah id ke daftar.

- [ ] **Step 1:** Tulis tes: `lfo_period_matches_rate`, `frac_delay_reads_fractional_position`, `svf_stays_bounded_under_fast_modulation`, `ducker_reduces_wet_while_dry_is_loud`, dan tes kontrak yang untuk tiap tipe di daftar menjalankan: (a) masukan derau, parameter di min/maks/NaN/±inf → semua keluaran finite dan `|x| < 8`; (b) blok 1, 64, 480, 1024 → keluaran sama bit dengan blok 1024; (c) `reset` lalu render ulang → sama bit; (d) tanpa alokasi selama `process` (penghitung `operator new` seperti di `engine_core_test.cpp`, dipindah ke harness); (e) impuls lalu senyap sepanjang `tailFrames()` + 1 detik → di bawah −80 dB. Daftar awal berisi node Tahap 1 sebagai pembuktian kontrak.
- [ ] **Step 2:** Jalankan `cmake --build build/engine-plain -j8 && ./build/engine-plain/engine_tests`. Expected: gagal kompilasi (header belum ada).
- [ ] **Step 3:** Implementasikan keempat blok.
- [ ] **Step 4:** Jalankan di konfigurasi polos, ASan+UBSan, dan TSan. Expected: 0 gagal.
- [ ] **Step 5:** Commit `test(engine): kontrak node dan blok DSP untuk efek kreatif`.

### Task 2: Saturasi, tremolo, filter

**Files:** Create `graph/nodes/{saturation,tremolo,filter}.cpp`; Modify `node_types.h`, `node_registry.cpp`, `builtin_nodes.h`, `CMakeLists.txt`; Test `tests/creative_nodes_test.cpp`.

**Interfaces:** `makeSaturation/Tremolo/Filter`, `saturationInfo/...`; urutan parameter persis tabel.

- [ ] **Step 1:** Tes: saturasi `mix=0` = masukan; drive 0 dB pada −30 dBFS berubah kurang dari 0,1 dB; drive 36 dB menambah harmonik ke-3 di atas −20 dB pada sinus 500 Hz dan puncak ≤ 1 sebelum `outputDb`. Tremolo: depth 0 = masukan; depth 1 rate 4 Hz menghasilkan 4 lembah per detik; `stereoPhase` 1 membuat L dan R berlawanan. Filter: LP 1 kHz meredam 8 kHz lebih dari 30 dB, HP kebalikannya, `lfoDepthOct` 2 menggeser pusat spektrum mengikuti LFO. Tambahkan ketiga id ke kontrak.
- [ ] **Step 2:** Jalankan, pastikan gagal.
- [ ] **Step 3:** Implementasikan. Saturasi: aproksimasi `tanh` rasional dengan kompensasi level, lalu one-pole `toneHz`. Aliasing dinilai lewat dengar di Task 8; bila kasar, tambahkan oversampling 2× sebagai ruling. Filter memakai `Svf`, koefisien diperbarui tiap 16 sampel berbasis sampel.
- [ ] **Step 4:** Tiga konfigurasi. Expected: 0 gagal.
- [ ] **Step 5:** Commit `feat(engine): node saturasi, tremolo, dan filter dengan LFO`.

### Task 3: Chorus, doubler, delay diperluas

**Files:** Create `graph/nodes/{chorus,doubler}.cpp`; Modify `delay.cpp` dan registrasi.

- [ ] **Step 1:** Tes: chorus `mix=0` atau `width=0` (L==R bila masukan L==R); `width=1` menghasilkan korelasi L/R di bawah 0,95 pada masukan mono; depth 0 jadi delay tetap. Doubler: impuls muncul sekitar `delayMs` ±2 ms, pan berlawanan. Delay: semua tes lama tetap lulus tanpa diubah; `pingPong=1` mengirim ulangan ganjil dan genap ke sisi bergantian; `highCutHz=1000` membuat ulangan ke-3 lebih redup di 5 kHz daripada ulangan ke-1; `duck=1` menurunkan wet lebih dari 6 dB selama sumber keras; feedback 0,95 ekornya meluruh.
- [ ] **Step 2:** Jalankan, pastikan gagal.
- [ ] **Step 3:** Implementasikan.
- [ ] **Step 4:** Tiga konfigurasi. Expected: 0 gagal.
- [ ] **Step 5:** Commit `feat(engine): node chorus dan doubler, delay dengan ping-pong dan filter umpan balik`.

### Task 4: Reverb FDN

**Files:** Create `dsp/fdn_reverb.{h,cpp}`, `graph/nodes/reverb.cpp`.

**Interfaces (Produces):** `FdnReverb { void prepare(); void reset(); void set(float size, float decayS, float damping); void tick(float inL, float inR, float& outL, float& outR); }` (wet saja, tanpa pre-delay).

- [ ] **Step 1:** Tes: RT60 terukur pada `decayS` 1, 2, 6 berada dalam ±25% target; energi per detik tidak pernah naik setelah impuls pada setelan maksimum; `damping` 1 membuat ekor frekuensi tinggi lebih cepat habis; L dan R ekor terdekorelasi saat `width=1`; pre-delay 100 ms menunda awal wet 4800 ±2 frame; mengubah `size` saat ekor berbunyi tidak menghasilkan lompatan sampel di atas 0,2.
- [ ] **Step 2:** Jalankan, pastikan gagal.
- [ ] **Step 3:** Implementasikan: 8 jalur dengan panjang prima saling lepas, matriks Hadamard, gain per jalur dari `decayS`, one-pole damping, modulasi kecil untuk mengurangi dering.
- [ ] **Step 4:** Tiga konfigurasi. Expected: 0 gagal.
- [ ] **Step 5:** Commit `feat(engine): node reverb FDN`.

### Task 5: Pitch granular dan Signalsmith

**Files:** Create `dsp/{granular_pitch,stretch_pitch}.{h,cpp}`, `graph/nodes/pitch.cpp`, `third_party/…`; Modify `CMakeLists.txt`.

**Interfaces (Produces):** dua kelas dengan `void prepare(); void reset(); void setRatio(float); void process(const float* inL, const float* inR, float* outL, float* outR, int frames); int latencyFrames() const;`

- [ ] **Step 1:** Tes: sinus 440 Hz dengan +12, −12, dan +7 semitone menghasilkan puncak spektrum di 880, 220, dan 659 Hz (±1%), untuk kedua node; `semitones=0, mix=1` pada `PITCH_HQ` sama dengan masukan yang ditunda `latencyFrames()` dengan korelasi di atas 0,95; `mix` 0,5 tidak menghasilkan comb (kering tertunda sejajar); bypass node sejajar latensi; kontrak (termasuk tanpa alokasi saat rasio berubah).
- [ ] **Step 2:** Jalankan, pastikan gagal.
- [ ] **Step 3:** Implementasikan. Granular: dua butir berselang dengan jendela Hann. Signalsmith: `SignalsmithStretch<float>` dengan **seed tetap**, `presetCheaper`, buffer disiapkan di `prepare`.
- [ ] **Step 4:** Tiga konfigurasi, lalu `./gradlew --no-daemon :engine:assembleRelease && scripts/check_engine_16kb.sh engine/build/outputs/aar/engine-release.aar`. Expected: 0 gagal, semua `.so` `0x4000`.
- [ ] **Step 5:** Commit `feat(engine): node pitch granular dan Signalsmith`.

Bila Signalsmith mengalokasi di `process` atau hasilnya bergantung pada ukuran blok, bungkus dengan FIFO blok tetap dan catat sebagai ruling.

### Task 6: Shimmer

**Files:** Create `graph/nodes/shimmer.cpp`.

- [ ] **Step 1:** Tes: `amount` 0 berbunyi seperti reverb (tanpa energi di 880 Hz dari sumber 440 Hz); `amount` 1 arah naik memunculkan 880 Hz di ekor, arah turun 220 Hz; untuk kedua `algorithm`, setelan maksimum lalu senyap 30 detik → RMS detik ke-30 lebih rendah daripada detik ke-5 dan puncak seluruhnya di bawah 2; kontrak.
- [ ] **Step 2:** Jalankan, pastikan gagal.
- [ ] **Step 3:** Implementasikan: pitch di jalur umpan balik `FdnReverb`, per blok internal tetap, dengan high-cut dan gain loop yang dinormalkan sehingga total di bawah 1 (cacat spike granular fb 0,38 tidak boleh terulang).
- [ ] **Step 4:** Tiga konfigurasi. Expected: 0 gagal.
- [ ] **Step 5:** Commit `feat(engine): node shimmer`.

### Task 7: Kotlin, validator, dan JNI

**Files:** Modify `NodeType.kt`, `GraphValidator.kt`; Test `NodeTypeTest.kt`, `GraphValidatorTest.kt`, `EngineDeviceTest.kt`.

**Interfaces (Produces):** `NodeType.{SATURATION, TREMOLO, FILTER, CHORUS, DOUBLER, REVERB, PITCH, PITCH_HQ, SHIMMER}`; galat `TOO_MANY_HQ_PITCH` bila `PITCH_HQ` + `SHIMMER` > 2.

- [ ] **Step 1:** Tes: id dan tabel parameter tiap tipe persis tabel di atas; 2 node HQ lolos, 3 ditolak; graf kreatif bercabang lolos validasi dan `GraphCodec`.
- [ ] **Step 2:** `./gradlew --no-daemon :engine:testDebugUnitTest`. Expected: gagal.
- [ ] **Step 3:** Implementasikan.
- [ ] **Step 4:** Jalankan ulang plus `:app:testDebugUnitTest :app:lintDebug`. Expected: hijau.
- [ ] **Step 5:** Commit `feat(engine): tipe node efek kreatif di model graf`.

### Task 8: Alat render host dan file dengar (gate dengar)

**Files:** Create `tools/engine_render.cpp`, `scripts/dengar.py`; Modify `CMakeLists.txt` (target `engine_render`, hanya host).

**Interfaces:** `engine_render <in.fxpc> <out.wav> <node>[:p=v,...] ...` menyusun rantai berurutan dan memakai `renderOffline`. `dengar.py <folder_bahan> <folder_hasil>` mengonversi bahan ke FXPC 48 kHz lewat ffmpeg, merender 3 setelan (halus, sedang, ekstrem) tiap efek dan pitch dua algoritma, dengan level disamakan supaya perbandingan adil, lalu menulis `daftar.md`.

- [ ] **Step 1:** Tes host: render rantai `gain` atas FXPC buatan menghasilkan WAV sepanjang sumber + ekor; node tak dikenal dan parameter tak dikenal gagal dengan pesan.
- [ ] **Step 2:** Jalankan, pastikan gagal.
- [ ] **Step 3:** Implementasikan.
- [ ] **Step 4:** Siapkan bahan (ucapan, nyanyian, instrumen) berlisensi CC0 atau domain publik, atau file dari user, di `~/Documents/voca-dengar/bahan` (di luar repo; sumber dicatat). Jalankan skrip, periksa puncak dan durasi tiap hasil.
- [ ] **Step 5:** Commit `feat(engine): alat render host untuk file dengar`.
- [ ] **Step 6 (berhenti):** user mendengarkan dan menilai. Perbaiki yang ditolak, render ulang. Pilihan algoritma pitch diputuskan di sini; node atau parameter yang kalah dihapus beserta tesnya.

### Task 9: Beban CPU di HP (minta izin)

**Files:** Modify `EngineDeviceTest.kt`.

- [ ] **Step 1:** Tes perangkat `creativeNodeCost` (tiap node sendiri, 5 detik) dan `creativeGraphRunsWithoutXruns` (chorus + shimmer di satu cabang, doubler + delay + filter di cabang lain, lalu saturasi, reverb, limiter; 10 detik, buffer 2×). Gate: xrun tidak bertambah setelah detik pertama, rata-rata di bawah 50% anggaran.
- [ ] **Step 2:** Jalankan `:engine:connectedDebugAndroidTest` setelah izin. Catat µs rata-rata dan puncak per node.
- [ ] **Step 3:** Bila melewati anggaran, turunkan biaya (jalur FDN, preset Signalsmith) atau batas R4, lalu ukur ulang.
- [ ] **Step 4:** Commit `test(engine): beban node kreatif di HP`.

### Task 10: Verifikasi akhir, review, dokumen

- [ ] **Step 1:** Tes host tiga konfigurasi, `:dsp:test :engine:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :engine:assembleRelease :app:assembleRelease`, skrip 16 KB.
- [ ] **Step 2:** Hapus modul `:spike` (kode pakai sekali sudah dipindah), catat di vault.
- [ ] **Step 3:** Review akhir independen (Opus, high) dengan Review Focus. Perbaiki Critical dan Important dengan tes gagal dulu.
- [ ] **Step 4:** Perbarui Roadmap, arsitektur (bagian 12), spesifikasi, README vault, dan Decision Log (algoritma pitch, hasil dengar). Fakta terukur dipisah dari penilaian dengar.
- [ ] **Step 5:** Commit, push, pastikan CI hijau.
