---
title: "Rencana implementasi Tahap 2: port DSP v1 ke node dan Noise Reduction offline"
type: plan
status: draft
updated: 2026-12-23
tags: [voca, v2, tahap-2, dsp, cpp, noise-reduction, rencana]
---

# Rencana implementasi Tahap 2: port DSP v1 ke node dan Noise Reduction offline

> **Untuk pekerja agentik:** WAJIB pakai `superpowers:executing-plans` (atau `superpowers:subagent-driven-development`) untuk menjalankan rencana ini task demi task. Langkah memakai kotak centang (`- [ ]`).

**Tujuan:** rantai DSP studio v1 (HPF, expander, EQ 3 band, de-esser, kompresor, normalisasi LUFS, limiter) berjalan sebagai node di mesin C++ dengan hasil setara versi Kotlin, ditambah Noise Reduction sebagai node offline yang hasilnya di-cache lalu dibaca graf real-time.

**Arsitektur:** enam node baru di `engine_core` (HPF, EQ3, Expander, De-esser, Kompresor, Limiter) dengan dinamika stereo-linked, state `double`, dan koefisien dihitung dengan rumus yang sama dengan `:dsp`. Analisis seluruh-sinyal (loudness, puncak, noise floor, pre-gain otomatis) bukan node: ia pengukur C++ yang dipanggil Kotlin untuk mengisi parameter Gain di graf preset. Noise Reduction adalah node yang hanya ada di model Kotlin: perencana graf melepasnya dan mengganti sumber dengan cache hasil render denoiser.

**Tech Stack:** C++17 (NDK 29.0.14206865, CMake 3.22.1), Kotlin, JUnit 4, harness tes host dari Tahap 1, vektor emas dari `:dsp`, sherpa-onnx 2.0.3 dan onnxruntime 1.28.2 (sudah ada di `app/libs`).

**Spec:** [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]], [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]] (bagian 4 dan 10), [[02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction]], hasil Tahap 1 di [[03-Execution/06-Roadmap-V2]]. Keputusan D-070 sampai D-079 ([[06-Project-Management/02-Decision-Log|Decision Log]]). Rencana sebelumnya: [[03-Execution/07-Rencana-Implementasi-Tahap-1-Mesin-Inti]].

## Global Constraints

- Semua kerja di branch `v2/audio-editor`. Tanpa issue dan PR. `main` tidak diubah. Commit memakai path eksplisit (`git add -- <path>`), tidak pernah menyertakan `AGENTS.md`. Judul commit menyebut apa perubahannya, tanpa kata ganti orang pertama. Komentar dan dokumen berbahasa Indonesia.
- Semua batasan real-time dan determinisme Tahap 1 tetap berlaku: tanpa alokasi, kunci, I/O, atau JNI di callback; `ScopedFlushToZero` di setiap thread yang memanggil `renderBlock`; `-ffp-contract=off` tanpa `-ffast-math`; internal 48 kHz stereo float, blok maksimum 1024 frame; node memakai `sanitizeParam` dan `SmoothedValue`.
- **ABI hanya `arm64-v8a` dan `x86_64`** (D-078). Semua `.so` harus `0x4000`. Skrip `scripts/check_engine_16kb.sh` dan `scripts/check_sherpa_16kb.sh` harus lulus tanpa pengecualian.
- **Setara dengan `:dsp`:** rumus koefisien, urutan operasi, dan konstanta sama dengan Kotlin. State filter dan envelope bertipe `double`, keluaran `float`. Tolerans paritas awal `1e-4` mutlak terhadap vektor emas; ukur selisih sebenarnya, lalu tetapkan `10×` selisih terukur (tidak lebih dari `1e-4`) dan catat di ledger sebagai ruling.
- **Dinamika stereo-linked:** detektor memakai `max(|L|, |R|)`, gain yang sama dipakai kedua kanal. Filter linear dijalankan per kanal. Dengan `L == R` hasilnya identik dengan versi mono v1.
- Konstanta nilai node mengikuti `StudioPreset`/`StudioDspConfig` v1. Nilai bawaan parameter, rentang, dan urutan ada di tabel tiap task dan harus sama persis di `NodeType.kt`.
- **Tanpa dependency eksternal baru.** `testImplementation(project(":dsp"))` di `:engine` dan `implementation(project(":engine"))` di `:app` adalah ketergantungan antarmodul sendiri. Dependency baru lain butuh izin.
- Tes di HP: minta izin dulu sebelum `adb install` atau `connectedAndroidTest`. Tes `:engine` memakai paket `id.voca.engine.test`. Tes perangkat tanpa pemutaran audio dibekukan OEM bila lebih dari beberapa detik, jadi perilaku non-audio diuji di JVM. Kembalikan pengaturan HP yang diubah. **Jangan menjalankan Gradle `connectedAndroidTest` untuk `:app`** (meng-uninstall app dan menghapus datanya).
- Di luar lingkup Tahap 2: node kreatif (Tahap 3), Room, Library, UI, encoder format, resampler, ekspor LUFS stereo detail dan true peak (Tahap 4b), integrasi Noise Reduction ke antrean FGS Library (Tahap 4).

## Keputusan rancangan (diambil di rencana ini, dapat dikoreksi)

| # | Keputusan | Alasan |
|---|---|---|
| R1 | Normalisasi LUFS, pre-gain otomatis, dan ambang expander otomatis **bukan node**. Pengukur C++ menganalisis berkas, Kotlin mengisi parameter Gain/Expander di graf preset | Butuh seluruh sinyal (dua lintasan), tidak bisa real-time. Ekspor dan pratinjau tetap memakai graf yang sama |
| R2 | Analisis berjalan di `mid = (L+R)/2` bila sumber dual-mono (`monoMode = true`), sehingga hasilnya identik dengan v1. Mode stereo memakai jumlah daya per kanal ala BS.1770 | Hasil v1 (mono) tidak boleh bergeser 3 LU. Ekspor stereo asli dimatangkan di Tahap 4b |
| R3 | Limiter: lookahead tetap 5 ms (240 frame) sebagai latensi node, parameter hanya `ceilingDb` dan `releaseMs` | Latensi graf harus konstan supaya kompensasi dan ekor tetap benar |
| R4 | Noise Reduction memproses **mid mono**; keluarannya ditulis dual-mono (`L = R`) | Model-model v1 adalah denoiser ucapan mono. Efeknya pada sumber stereo asli dicatat sebagai batas |
| R5 | Node `NOISE_REDUCTION` hanya ada di Kotlin (`id = 40`), dan harus menjadi satu-satunya konsumen `SOURCE` | Mesin hanya punya satu sumber. Cabang kering paralel dari sumber mentah tidak didukung di Tahap 2 |
| R6 | `:app` bergantung pada `:engine`; adaptor Sherpa dan MossFormer berada di `:app`, logika render dan cache di kelas yang bisa dites di JVM | `:engine` tidak boleh bergantung pada sherpa-onnx. Tes `:app` perangkat dilarang (hapus data), jadi logika diuji dengan denoiser palsu |

## Review Focus

Masukan atau kondisi yang tidak disebut spek tapi paling mungkin merusak pemakaian nyata. Tiap baris punya tes di task pemiliknya.

1. **Parameter NaN, tak hingga, atau ekstrem** (frekuensi mendekati Nyquist, Q 0 atau sangat besar, rasio < 1) pada semua node baru tidak menghasilkan NaN atau filter tidak stabil (Task 2 sampai 7).
2. **Senyap digital dan sinyal sangat pendek** (0 sampai beberapa frame, di bawah lookahead limiter): tanpa NaN, tanpa denormal, panjang keluaran = panjang masukan, hasil ekspor tidak terpotong (Task 4 sampai 7).
3. **Sinyal sangat keras atau clipping dan offset DC:** limiter menahan puncak di bawah ceiling (toleransi `1e-6`), kompresor stabil (Task 6, 7).
4. **Parameter digeser saat jalan** (`setParam` tiap blok) tanpa NaN, lonjakan, atau klik: koefisien biquad diperbarui halus (Task 3, 4, 5).
5. **Sinyal stereo asimetris** (L keras, R senyap): gain dinamika sama di kedua kanal, rasio L/R terjaga (Task 4, 5, 6, 7).
6. **Loudness sinyal senyap, di bawah 400 ms, atau hanya noise:** `-inf` ditangani dan auto-level tidak menerapkan gain tak terhingga (batas ±24 dB seperti v1) (Task 8, 9).
7. **Noise Reduction: sumber 0 frame, bukan 48 kHz, model hilang, dibatalkan di tengah, penyimpanan penuh:** status jelas, tanpa cache setengah jadi, cache basi (sumber atau parameter berubah) tidak dipakai (Task 10, 11).
8. **Graf dengan Noise Reduction yang bukan satu-satunya konsumen `SOURCE`, atau lebih dari satu node Noise Reduction:** ditolak validator dengan galat yang jelas (Task 10).

---

## Struktur berkas

Kode native di `engine/src/main/cpp/`; Kotlin di `engine/src/main/kotlin/id/voca/engine/`.

| Berkas | Tanggung jawab |
|---|---|
| `dsp/biquad.{h,cpp}`, `dsp/db_util.h` | biquad `double` DF2T, pembuat koefisien (HPF-4, shelf, peaking, bandpass), utilitas dB |
| `graph/nodes/{hpf,eq3,expander,deesser,compressor,limiter}.cpp`, `builtin_nodes.h` | node baru dan info parameternya |
| `graph/node_types.h`, `node_registry.cpp` | id 14 sampai 19 |
| `analysis/analyzer.{h,cpp}` | pengukur LUFS, puncak, noise floor, pembaca FXPC dan WAV float |
| `jni/engine_jni.cpp` | `paramInfo`, `analyze` |
| `tests/golden/*.f32`, `tests/golden_test_util.h`, `tests/dsp_parity_test.cpp`, `tests/*_test.cpp` | vektor emas dan tes host |
| `NodeType.kt`, `GraphValidator.kt`, `StudioPresets.kt`, `AutoLevel.kt`, `AudioAnalysis.kt` | model Kotlin |
| `PcmCacheReader.kt`, `PcmCacheWriter.kt`, `EnginePlanner.kt` | cache streaming dan perencana graf dengan Noise Reduction |
| `app/.../core/audio/NoiseReductionRenderer.kt`, `SherpaDenoiseAdapter.kt`, `MossFormerDenoiseAdapter.kt` | render Noise Reduction di `:app` |

Modul `:dsp` tidak diubah (tetap acuan paritas sampai dipensiunkan).

---

### Task 1: ABI 64-bit saja dan `:app` bergantung pada `:engine`

**Files:**
- Modify: `engine/build.gradle.kts`, `app/build.gradle.kts`, `scripts/check_engine_16kb.sh`, `.github/workflows/android-ci.yml`, `VOCA-Vault/02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2.md` (bagian 6)
- Test: `scripts/check_engine_16kb.sh`, `scripts/check_sherpa_16kb.sh` (tanpa berkas tes baru)

**Interfaces:**
- Produces: `:app` dapat memakai kelas `id.voca.engine.*`. ABI build: `arm64-v8a`, `x86_64`.

- [ ] **Step 1: Tulis syarat yang gagal.** Ubah `scripts/check_engine_16kb.sh` supaya ELF32 juga menggagalkan (hapus perlakuan INFO), lalu jalankan pada AAR rilis saat ini (`engine/build/outputs/aar/engine-release.aar`, masih memuat armeabi-v7a). Expected: exit 1, daftar `.so` armeabi-v7a di bawah `0x4000`.
- [ ] **Step 2: Hapus ABI 32-bit.** `engine/build.gradle.kts`: `abiFilters` jadi `arm64-v8a` dan `x86_64`. `app/build.gradle.kts`: tambah `implementation(project(":engine"))` dan `ndk { abiFilters += listOf("arm64-v8a", "x86_64") }` di `defaultConfig` supaya library Sherpa 32-bit tidak ikut dipaketkan. Bangun ulang AAR rilis dan jalankan skrip. Expected: exit 0, pesan sukses tanpa baris INFO.
- [ ] **Step 3: Bangun app.** `./gradlew --no-daemon :app:assembleDebug :app:assembleRelease`. Expected: `BUILD SUCCESSFUL`. Periksa `unzip -l` APK rilis: `lib/arm64-v8a/libengine.so` dan `lib/x86_64/libengine.so` ada, tidak ada `armeabi-v7a`. Jalankan `./scripts/check_sherpa_16kb.sh`. Expected: tanpa `FAIL`. Bila R8 menghapus kelas `NativeEngine`, tambahkan aturan konsumen `-keep class id.voca.engine.NativeEngine { native <methods>; }` di `engine/consumer-rules.pro` (dan daftarkan di `consumerProguardFiles`).
- [ ] **Step 4: Perbarui CI** (`android-ci.yml`): langkah `check_engine_16kb.sh` pada `:engine:assembleRelease` AAR ditambahkan setelah build rilis `:app`. Perbarui dokumen arsitektur bagian 6 (ABI 64-bit, rujukan D-078) dan Roadmap bila perlu.
- [ ] **Step 5: Jalankan seluruh tes JVM dan lint.** `./gradlew --no-daemon :dsp:test :engine:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug`. Expected: hijau (lint tanpa error baru).
- [ ] **Step 6: Commit dan push.** `git add -- engine/build.gradle.kts engine/consumer-rules.pro app/build.gradle.kts scripts/check_engine_16kb.sh .github/workflows/android-ci.yml VOCA-Vault`, pesan `build: ABI 64-bit saja dan :app bergantung pada :engine`. Pastikan CI hijau.

---

### Task 2: Primitif DSP C++ dan infrastruktur vektor emas

**Files:**
- Create: `cpp/dsp/biquad.{h,cpp}`, `cpp/dsp/db_util.h`, `cpp/tests/golden_test_util.h`, `cpp/tests/dsp_primitives_test.cpp`, `cpp/tests/golden/speech_in.f32`, `engine/src/test/kotlin/id/voca/engine/GoldenVectorsTest.kt`
- Modify: `cpp/CMakeLists.txt` (sumber baru, definisi `ENGINE_GOLDEN_DIR`), `engine/build.gradle.kts` (`testImplementation(project(":dsp"))`)

**Interfaces:**
- Produces (`dsp/biquad.h`): `struct BiquadCoeffs { double b0, b1, b2, a1, a2; }`; `BiquadCoeffs makeHighPass(double fs, double f, double q)`, `makeLowShelf(fs, f, gainDb, q)`, `makePeaking(fs, f, gainDb, q)`, `makeHighShelf(fs, f, gainDb, q)`, `makeBandPass(fs, f, q)`, `bypassCoeffs()`; `class Biquad { void set(const BiquadCoeffs&); double process(double x); void reset(); }` (DF2T, state `double`). Frekuensi dijepit ke `[10, 0.45·fs]` dan Q ke `[0.1, 20]`; `gainDb == 0` pada shelf dan peaking mengembalikan `bypassCoeffs()` seperti v1.
- Produces (`dsp/db_util.h`): `inline double toDb(double x)` = `20·log10(max(|x|, 1e-9))`, `inline double fromDb(double db)` = `10^(db/20)`.
- Produces (`tests/golden_test_util.h`): `std::vector<float> loadGolden(const char* name)` membaca `ENGINE_GOLDEN_DIR/<name>.f32` (float32 little-endian); `float maxAbsDiff(const std::vector<float>&, const std::vector<float>&)`.
- Produces (Kotlin): `GoldenVectorsTest` membangkitkan `speech_in` (36 000 sampel, 0,75 detik, mono, deterministik: lima segmen tingkat −50, −30, −12, −3, −40 dBFS dari sinus 220 Hz + derau LCG + semburan 6,5 kHz) dan, di task node berikutnya, tiap `<node>_out`. Mode pembaruan: `UPDATE_GOLDEN=1`.

- [ ] **Step 1: Tulis tes yang gagal.**
  - C++ `biquad_matches_kotlin_highpass_coefficients`: `makeHighPass(48000, 85, 0.541196100146197)` menghasilkan koefisien yang cocok (`1e-12`) dengan nilai yang dicetak `GoldenVectorsTest` ke `tests/golden/coeffs.txt` untuk `BiquadFilter.highPass`, `lowShelf`, `peakingEq`, `highShelf`, `bandPass` pada beberapa frekuensi dan gain.
  - `biquad_clamps_extreme_inputs`: frekuensi `0`, `fs`, `NaN`, Q `0` dan `1e9` menghasilkan koefisien terbatas (semua finite) dan filter yang keluarannya terbatas untuk impuls.
  - `shelf_zero_gain_is_bypass`.
  - Kotlin `GoldenVectorsTest.committed_input_matches_generator`: berkas `speech_in.f32` yang di-commit sama dengan hasil generator (`1e-7`); gagal dengan pesan jelas bila berkas belum ada.
- [ ] **Step 2: Jalankan, pastikan gagal** (berkas belum ada).
- [ ] **Step 3: Implementasikan** `biquad`, `db_util`, util tes, dan `GoldenVectorsTest` (tulis `speech_in.f32` dan `coeffs.txt` saat `UPDATE_GOLDEN=1`). Rumus koefisien disalin dari `BiquadFilter.kt` (RBJ cookbook) dengan `double`. Jalankan generator sekali, periksa ukuran berkas (`speech_in.f32` = 144 000 byte) dan commit.
- [ ] **Step 4: Jalankan, pastikan lulus.** `ctest` (polos, ASan+UBSan, TSan) dan `:engine:testDebugUnitTest`.
- [ ] **Step 5: Commit** `feat(engine): primitif biquad dan vektor emas untuk paritas DSP`.

---

### Task 3: Node HPF dan EQ 3 band, plus tabel parameter lintas bahasa

**Files:**
- Create: `cpp/graph/nodes/hpf.cpp`, `cpp/graph/nodes/eq3.cpp`, `cpp/tests/dsp_parity_test.cpp`, `cpp/tests/golden/hpf_out.f32`, `eq3_out.f32`
- Modify: `cpp/graph/node_types.h` (`kHpf = 14`, `kEq3 = 15`), `builtin_nodes.h`, `node_registry.cpp`, `cpp/CMakeLists.txt`, `cpp/jni/engine_jni.cpp` (`paramInfo`), `NodeType.kt`, `NativeEngine.kt`, `GoldenVectorsTest.kt`, `engine/src/androidTest/.../EngineDeviceTest.kt`

**Interfaces:**
- Consumes: `Biquad`, `makeHighPass`, `makeLowShelf`, `makePeaking`, `makeHighShelf` (Task 2); `SmoothedValue`, `sanitizeParam`.
- Produces: `makeHpf()` dan `hpfInfo()`, `makeEq3()` dan `eq3Info()`. `Node` ber-`paramCount` sesuai tabel. JNI `external fun paramInfo(type: Int): FloatArray?` mengembalikan `[default0, min0, max0, default1, ...]` atau `null` bila tipe tidak dikenal.

Parameter (default, min, max):

| Node | Parameter |
|---|---|
| `HPF` (14) | `cutoffHz` 85, 20, 400 |
| `EQ3` (15) | `lowFreq` 150, 40, 1000; `lowGainDb` 0, −18, 18; `midFreq` 320, 100, 8000; `midGainDb` 0, −18, 18; `midQ` 1.2, 0.2, 8; `highFreq` 6000, 1000, 16000; `highGainDb` 0, −18, 18 (Q shelf tetap 0,7071067811865476) |

- [ ] **Step 1: Tulis tes yang gagal.**
  - `hpf_matches_golden`: `loadGolden("speech_in")` diumpankan ke node HPF (cutoff 85) sebagai L dan R identik, blok 128 dan 1000 frame; keluaran L dan R keduanya cocok `hpf_out` dalam toleransi paritas.
  - `eq3_matches_golden`: preset PODCAST_WARM (low shelf 160 Hz +3 dB, peaking 400 Hz −2,5 dB Q 1,4, high shelf 5500 Hz +1,5 dB).
  - `hpf_block_size_independent`: keluaran blok 64 sama dengan blok 1024 (bit-identik).
  - `hpf_param_sweep_is_finite_and_continuous`: `setParam(0, f)` tiap blok dengan `f` naik 20 → 400 Hz; tidak ada NaN, dan lonjakan sampel ke sampel ≤ 0,05 untuk masukan sinus amplitudo 0,5 (Review Focus 4).
  - `hpf_eq3_nan_and_extreme_params`: NaN, ±inf, `0`, nilai sangat besar tidak menghasilkan NaN (Review Focus 1).
  - `registry_has_new_types`: `nodeInfo(14)` dan `nodeInfo(15)` ada, `paramCount` 1 dan 7.
  - Kotlin `NodeTypeTest`: entri `HPF(14)` dan `EQ3(15)` ada dengan nilai tabel di atas. Perangkat `nativeParamTablesMatchKotlin`: untuk semua `NodeType` kecuali `SOURCE`/`OUTPUT`/yang Kotlin-only, `NativeEngine.paramInfo(id)` sama persis dengan `ParamDef` (default, min, max) (menggantikan `nativeParamCountMatchesKotlin`).
- [ ] **Step 2: Jalankan, pastikan gagal** (tipe belum ada; golden belum ada).
- [ ] **Step 3: Implementasikan** kedua node. HPF = dua biquad bertingkat (Q `0.541196100146197` dan `1.3065629648763766`). EQ3 = tiga biquad seri. Koefisien dihitung ulang di thread audio tiap 32 sampel bila ada parameter sedang di-ramp, dan sekali di `reset()`; per kanal satu set state. `GoldenVectorsTest` menulis `hpf_out.f32` dan `eq3_out.f32` dari `HighPassFilter` dan `ParametricEq3Band` v1. Tambahkan entri `NodeType`, `paramInfo` JNI (satu fungsi, satu sumber kebenaran: `NodeInfo`).
- [ ] **Step 4: Jalankan, pastikan lulus.** `ctest` tiga konfigurasi, `:engine:testDebugUnitTest`. Catat selisih maksimum aktual vs golden. Tetapkan toleransi (lihat Global Constraints) dan catat ruling.
- [ ] **Step 5: Tes perangkat.** Minta izin, lalu jalankan `connectedDebugAndroidTest` untuk `:engine` (hanya APK tes yang dipasang). Expected: `nativeParamTablesMatchKotlin` dan seluruh tes lama lulus.
- [ ] **Step 6: Commit** `feat(engine): node HPF dan EQ 3 band setara :dsp, plus tabel parameter lintas bahasa`.

---

### Task 4: Node Expander

**Files:**
- Create: `cpp/graph/nodes/expander.cpp`, `cpp/tests/golden/expander_out.f32`
- Modify: `node_types.h` (`kExpander = 16`), `builtin_nodes.h`, `node_registry.cpp`, `CMakeLists.txt`, `NodeType.kt`, `GoldenVectorsTest.kt`, `dsp_parity_test.cpp`

**Interfaces:**
- Consumes: `toDb`, `fromDb`, `SmoothedValue`.
- Produces: `makeExpander()`, `expanderInfo()`. Detektor `max(|L|,|R|)`; `gainReductionDb` dihaluskan dengan koefisien attack/release seperti `SoftExpander`; keluaran = masukan × `fromDb(-smoothedGr)` per kanal. `tailFrames() = 0`.

Parameter: `thresholdDb` −44 (−80, 0); `ratio` 2.2 (1, 10); `maxRangeDb` 14 (0, 40); `kneeDb` 6 (0, 24); `attackMs` 5 (0.1, 100); `releaseMs` 140 (5, 2000). `enabled` v1 dipetakan ke bypass node.

- [ ] **Step 1: Tulis tes yang gagal.**
  - `expander_matches_golden` (preset NATURAL_CLEAN: −46 dB, rasio 2,0, rentang 12; blok 128 dan 1000; L dan R identik).
  - `expander_silence_and_dc`: masukan nol sepanjang 1 detik dan offset DC 0,1 menghasilkan keluaran finite, tanpa denormal (periksa dengan `std::fpclassify`) (Review Focus 2, 3).
  - `expander_stereo_linked`: L = sinus keras, R = 0,01× sinus; rasio R/L keluaran sama dengan rasio masukan (±1e-6) pada semua sampel (Review Focus 5).
  - `expander_params_sanitized`: NaN, ±inf, rasio 0, knee negatif → keluaran finite (Review Focus 1).
  - Kotlin `NodeTypeTest`: entri `EXPANDER(16)` sesuai tabel.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** `ExpanderNode` memakai persamaan `computeGainReductionDb` v1 (soft knee kuadratik, batas `maxRangeDb`) dengan `double`. Hasilkan `expander_out.f32` dari `SoftExpander`.
- [ ] **Step 4: Jalankan, pastikan lulus** (tiga konfigurasi `ctest` dan tes JVM). Catat selisih terukur.
- [ ] **Step 5: Commit** `feat(engine): node Expander stereo-linked setara SoftExpander`.

---

### Task 5: Node De-esser

**Files:**
- Create: `cpp/graph/nodes/deesser.cpp`, `cpp/tests/golden/deesser_out.f32`
- Modify: `node_types.h` (`kDeEsser = 17`), `builtin_nodes.h`, `node_registry.cpp`, `CMakeLists.txt`, `NodeType.kt`, `GoldenVectorsTest.kt`, `dsp_parity_test.cpp`

**Interfaces:**
- Consumes: `makeBandPass`, `Biquad`, `toDb`, `fromDb`.
- Produces: `makeDeEsser()`, `deEsserInfo()`. Per kanal band-pass sibilansi `sib`; detektor `max(|sibL|, |sibR|)` dalam dB; reduksi target `min(overshoot·0.75, maxReductionDb)`; keluaran = `x − sib·(1 − bandGain)` per kanal.

Parameter: `centerFreqHz` 6500 (2000, 12000); `q` 1.6 (0.3, 8); `thresholdDb` −22 (−60, 0); `maxReductionDb` 6 (0, 24); `attackMs` 2 (0.1, 50); `releaseMs` 45 (5, 500).

- [ ] **Step 1: Tulis tes yang gagal.**
  - `deesser_matches_golden` (VOICEOVER_CRISP: 6800 Hz, −23 dB, 7 dB).
  - `deesser_reduces_sibilance_not_low`: masukan sinus 200 Hz + semburan 6,5 kHz; energi 200 Hz berubah < 0,1 dB, semburan turun ≥ 3 dB.
  - `deesser_stereo_linked_and_extreme_params` (L keras R senyap; NaN, ±inf, frekuensi mendekati Nyquist menghasilkan keluaran finite) (Review Focus 1, 5).
  - Kotlin `NodeTypeTest`: entri `DEESSER(17)`.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** dan hasilkan `deesser_out.f32` dari `DeEsser`.
- [ ] **Step 4: Jalankan, pastikan lulus.** Catat selisih terukur.
- [ ] **Step 5: Commit** `feat(engine): node De-esser stereo-linked setara DeEsser`.

---

### Task 6: Node Kompresor

**Files:**
- Create: `cpp/graph/nodes/compressor.cpp`, `cpp/tests/golden/compressor_out.f32`
- Modify: `node_types.h` (`kCompressor = 18`), `builtin_nodes.h`, `node_registry.cpp`, `CMakeLists.txt`, `NodeType.kt`, `GoldenVectorsTest.kt`, `dsp_parity_test.cpp`

**Interfaces:**
- Consumes: `toDb`, `fromDb`, `SmoothedValue`.
- Produces: `makeCompressor()`, `compressorInfo()`. Feed-forward dengan soft knee kuadratik (Giannoulis 2012) di domain dB seperti `DynamicRangeCompressor`; detektor `max(|L|,|R|)`; gain = `fromDb(-smoothedGr + makeup)`.

Parameter: `thresholdDb` −18 (−60, 0); `ratio` 2.2 (1, 20); `kneeDb` 6 (0, 24); `attackMs` 10 (0.1, 200); `releaseMs` 120 (5, 2000); `makeupDb` 0 (−12, 24).

- [ ] **Step 1: Tulis tes yang gagal.**
  - `compressor_matches_golden` (PODCAST_WARM: −20 dB, rasio 3, attack 10, release 140).
  - `compressor_static_curve`: sinus 1 kHz tetap di −6 dBFS, ambang −18, rasio 4, knee 0, setelah 1 detik gain reduction ≈ 9 dB (±0,2 dB).
  - `compressor_silence_clipping_dc` (nol, +6 dBFS clipping, DC) finite dan tanpa denormal (Review Focus 2, 3).
  - `compressor_stereo_linked` (Review Focus 5).
  - Kotlin `NodeTypeTest`: entri `COMPRESSOR(18)`.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** dan hasilkan `compressor_out.f32` dari `DynamicRangeCompressor`.
- [ ] **Step 4: Jalankan, pastikan lulus.** Catat selisih terukur.
- [ ] **Step 5: Commit** `feat(engine): node Kompresor stereo-linked setara DynamicRangeCompressor`.

---

### Task 7: Node Limiter lookahead, dan review independen pertama

**Files:**
- Create: `cpp/graph/nodes/limiter.cpp`, `cpp/tests/golden/limiter_out.f32`
- Modify: `node_types.h` (`kLimiter = 19`), `builtin_nodes.h`, `node_registry.cpp`, `CMakeLists.txt`, `NodeType.kt`, `GoldenVectorsTest.kt`, `dsp_parity_test.cpp`, `offline_renderer_test.cpp`

**Interfaces:**
- Consumes: `fromDb`, kompensasi latensi `CompiledGraph` (sudah ada), `OfflineRenderer`.
- Produces: `makeLimiter()`, `limiterInfo()`. `latencyFrames() == 240` dan `tailFrames() == 240` (konstan, R3). Algoritma `PeakLimiter` v1: gain yang diperlukan `ceiling/mag` dari `max(|L|,|R|)`, minimum geser (deque monoton) atas jendela `lookahead + 1`, penghalusan attack `exp(-2.2/lookahead)` dan release dari `releaseMs`, keluaran = sampel tertunda × `min(smoothedGain, requiredGain)` dijepit ke ±ceiling.

Parameter: `ceilingDb` −1 (−24, 0); `releaseMs` 50 (5, 500).

- [ ] **Step 1: Tulis tes yang gagal.**
  - `limiter_matches_golden`: masukan `speech_in` × 4 (supaya melewati ceiling), keluaran setelah membuang 240 frame awal cocok `limiter_out` (panjang sama dengan masukan karena ekor 240 frame di-flush).
  - `limiter_never_exceeds_ceiling`: masukan acak ±4,0 dan sinus clipping; `max|out| <= 10^(ceiling/20) + 1e-6` (Review Focus 3).
  - `limiter_short_inputs`: sumber 0, 1, 100, 239, 240, 241 frame lewat `renderOffline` menghasilkan panjang keluaran = panjang masukan dan semua finite (Review Focus 2).
  - `limiter_graph_latency_reported`: graf `SOURCE → LIMITER → OUTPUT` melaporkan `graphLatencyFrames == 240`; render offline membuangnya dan bit-identik dengan keluaran limiter tanpa kompensasi setelah digeser 240.
  - `limiter_stereo_linked`: L keras, R senyap; rasio gain sama (Review Focus 5).
  - Kotlin `NodeTypeTest`: entri `LIMITER(19)`.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** dan hasilkan `limiter_out.f32` dari `PeakLimiter` (mode `processInPlace`).
- [ ] **Step 4: Jalankan, pastikan lulus** (tiga konfigurasi, termasuk TSan). Catat selisih terukur.
- [ ] **Step 5: Commit** `feat(engine): node Limiter lookahead setara PeakLimiter`.
- [ ] **Step 6: Review independen pertama.** Bangun paket review (`review-package`) dari baseline Tahap 2 sampai `HEAD` dan jalankan agent `reviewer` (Opus, high) dengan fokus: kebenaran paritas (apakah tes benar-benar membedakan salah dari benar), keamanan real-time di enam node, stabilitas numerik, dan celah Review Focus 1 sampai 5. Nilai ulang tingkat temuan, perbaiki Critical dan Important dengan TDD (RED→GREEN), catat sisanya sebagai minor di ledger.

---

### Task 8: Pengukur analisis (LUFS, puncak, noise floor)

**Files:**
- Create: `cpp/analysis/analyzer.{h,cpp}`, `cpp/tests/analyzer_test.cpp`, `cpp/tests/golden/analysis_*.txt`
- Modify: `CMakeLists.txt`, `cpp/jni/engine_jni.cpp` (`analyze`), `NativeEngine.kt`, `GoldenVectorsTest.kt`

**Interfaces:**
- Produces (C++):
  - `struct AnalysisResult { double lufs; double peakDb; double noiseFloorDb; double roomToneDb; int64_t frames; }`.
  - `bool analyzeFile(const char* path, int64_t startFrame, int64_t endFrame, bool monoMode, AnalysisResult* out, std::string* error)`: membaca FXPC (magic `FXPC`) atau WAV float32 stereo 48 kHz yang ditulis `WavFloatSink` (header 44 byte). `monoMode = true` menganalisis `mid = (L+R)/2` sebagai sinyal mono (R2). Mode stereo memakai jumlah daya per kanal ala BS.1770. `peakDb` = puncak sampel terbesar kedua kanal (`-inf` bila ≤ 1e-12). `noiseFloorDb` dan `roomToneDb` = port `NoiseFloorAnalyzer.measureNoiseFloorDb` dan `measureRoomToneDb` (HPF 85 Hz lalu persentil 10 dan 50 dari RMS jendela 200 ms).
  - Fungsi murni: `double measureIntegratedLufs(const float* l, const float* r, size_t n, bool monoMode)`.
- Produces (Kotlin): `NativeEngine.analyze(path: String, startFrame: Long, endFrame: Long, monoMode: Boolean): DoubleArray?` (`[lufs, peakDb, noiseFloorDb, roomToneDb, frames]`, `null` bila gagal, pesan lewat `NativeEngine.analyzeError(): String`) dan `data class AnalysisResult(val lufs: Double, val peakDb: Double, val noiseFloorDb: Double, val roomToneDb: Double, val frames: Long)` (nilai `-inf` dipertahankan sebagai `Double.NEGATIVE_INFINITY`).

- [ ] **Step 1: Tulis tes yang gagal.**
  - `lufs_matches_kotlin_mono`: `speech_in` (mono, `monoMode=true`) cocok dengan `LoudnessNormalizer.measureIntegratedLufs` (nilai di `analysis_lufs.txt` dari generator) dalam 0,01 LU.
  - `lufs_dual_mono_stereo_is_plus_3db`: mode stereo pada L = R = `speech_in` = nilai mono + 3,0103 (±0,02).
  - `lufs_edge_cases`: 0 frame, 100 frame, senyap, 399 ms, dan hanya derau di bawah −70 LUFS menghasilkan `-inf` tanpa crash (Review Focus 6).
  - `peak_and_noise_floor_match_kotlin` (±0,05 dB).
  - `analyze_file_formats`: berkas FXPC dan WAV float berisi sinyal yang sama menghasilkan hasil sama; berkas terpotong atau magic salah mengembalikan `false` dengan pesan jelas.
  - Kotlin: `NativeEngine.analyze` di tes perangkat `analyzeMatchesDsp` (Step 5).
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** `analyzer`: filter K-weighting 48 kHz dengan koefisien persis `LoudnessNormalizer.createKWeightingFilters`, blok 400 ms hop 100 ms, gerbang absolut −70 dan relatif −10 LU, dua pembacaan berkas (puncak dan ukuran, lalu hitung) tanpa memuat seluruh berkas ke memori (potongan 8192 frame). Generator Kotlin menulis `analysis_*.txt`.
- [ ] **Step 4: Jalankan, pastikan lulus.** `ctest` tiga konfigurasi dan `:engine:testDebugUnitTest`.
- [ ] **Step 5: Tes perangkat** `analyzeMatchesDsp`: sinyal sintetis 8 detik ditulis lewat `PcmCache.write`, lalu hasil `analyze` dibandingkan dengan `:dsp` di perangkat (butuh `androidTestImplementation(project(":dsp"))`). Minta izin sebelum menjalankan.
- [ ] **Step 6: Commit** `feat(engine): pengukur LUFS, puncak, dan noise floor setara :dsp`.

---

### Task 9: Preset graf dan AutoLevel

**Files:**
- Create: `engine/src/main/kotlin/id/voca/engine/StudioPresets.kt`, `AutoLevel.kt`, `AudioAnalysis.kt`, `engine/src/test/kotlin/id/voca/engine/StudioPresetsTest.kt`, tes perangkat `engine/src/androidTest/.../StudioChainParityTest.kt`

**Interfaces:**
- Consumes: semua node Task 3 sampai 7, `NativeEngine.analyze` (Task 8), `OfflineExport.renderWith`.
- Produces:
  - `enum class StudioPresetId { NATURAL_CLEAN, PODCAST_WARM, VOICEOVER_CRISP }` dan `data class StudioPresetSpec` dengan semua angka v1 (sama dengan `StudioPreset`).
  - `data class AutoLevelOptions(val preGainTargetLufs: Double = -20.0, val maxPreGainDb: Double = 24.0, val autoExpanderThreshold: Boolean = false, val targetLufs: Double = -16.0)` (nilai bawaan sama dengan `StudioDspConfig` v1).
  - `data class AutoLevelResult(val inputLufs: Double, val preGainDb: Double, val expanderThresholdDb: Double, val normalizeGainDb: Double)`.
  - `object StudioPresets { fun graph(id: StudioPresetId, auto: AutoLevelResult? = null, targetLufs: Double = -16.0): GraphSpec }`: urutan `SOURCE(0) → HPF(1) → GAIN pre(2) → EXPANDER(3) → EQ3(4) → DEESSER(5) → COMPRESSOR(6) → GAIN normalize(7) → LIMITER(8) → OUTPUT(9)`. Tanpa `auto`, kedua Gain 0 dB dan ambang expander dari preset.
  - `object AutoLevel { suspend fun compute(source: File, id: StudioPresetId, options: AutoLevelOptions = AutoLevelOptions()): AutoLevelResult }` yang meniru `StudioDspChain` v1: ukur LUFS awal; render prefiks `SOURCE → HPF → OUTPUT` ke berkas sementara dan ukur LUFS dan puncaknya (pre-gain = `min(target − lufs, maxPreGain, 6 − peak)` bila `lufs < target`, abaikan ≤ 0,05 dB); opsi `autoExpanderThreshold` memakai `computePostAiExpanderThresholdDb(noiseFloor + preGain)`; render prefiks sampai kompresor dan ukur LUFS untuk `normalizeGainDb = clamp(targetLufs − lufs, ±24)`. Berkas sementara dihapus di `finally`. `-inf` pada tahap mana pun menghasilkan gain 0.
  - `object AudioAnalysis { fun measure(file: File, monoMode: Boolean = true, startFrame: Long = 0, endFrame: Long = -1): AnalysisResult? }`.

- [ ] **Step 1: Tulis tes yang gagal.**
  - JVM `StudioPresetsTest.values_equal_dsp_presets`: tiap angka `StudioPresetSpec` sama dengan `id.voca.dsp.StudioPreset` (HPF, tiga band EQ, expander, de-esser, kompresor, target, ceiling).
  - JVM `graph_is_valid_and_ordered`: `GraphValidator.validate` kosong, urutan node sesuai, parameter sesuai spec, dan dengan `AutoLevelResult` kedua Gain berisi nilainya.
  - JVM `autolevel_edge_cases` (backend render palsu lewat `RenderBackend`): hasil `-inf` → semua gain 0; berkas tidak ada → galat jelas; berkas sementara dihapus walau dibatalkan (Review Focus 6).
  - Perangkat `StudioChainParityTest.chain_matches_dsp`: sinyal ucapan sintetis 8 detik L = R. Referensi: `StudioDspChain.process` (`preGainDb`, `effectiveExpanderThresholdDb`, `appliedGainDb`, `samples`). V2: `StudioPresets.graph` diisi nilai-nilai itu, `OfflineExport.render` ke WAV, bandingkan kanal L dengan `samples`: selisih maksimum mutlak ≤ 1e-3 dan RMS selisih ≤ −80 dB (ukur, lalu tetapkan ruling bila beda). Dijalankan untuk tiga preset.
  - Perangkat `StudioChainParityTest.autolevel_matches_dsp`: `AutoLevel.compute` vs nilai v1 (`preGainDb` dan `appliedGainDb` dalam 0,05 dB).
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** tiga berkas Kotlin. Render prefiks memakai `OfflineExport.renderWith` pada graf prefiks dan hasil WAV dibaca `NativeEngine.analyze` (mode mono).
- [ ] **Step 4: Jalankan tes JVM, pastikan lulus.** `:engine:testDebugUnitTest`.
- [ ] **Step 5: Tes perangkat.** Minta izin. Jalankan `connectedDebugAndroidTest` `:engine`. Expected: seluruh tes lulus, termasuk paritas rantai tiga preset. Catat selisih terukur dan ruling toleransi.
- [ ] **Step 6: Commit** `feat(engine): preset graf studio dan AutoLevel setara rantai v1`.

---

### Task 10: Cache PCM streaming dan node Noise Reduction di model Kotlin

**Files:**
- Create: `PcmCacheReader.kt`, `PcmCacheWriter.kt`, `EnginePlanner.kt`, `engine/src/test/kotlin/id/voca/engine/PcmCacheStreamTest.kt`, `EnginePlannerTest.kt`
- Modify: `NodeType.kt` (`NOISE_REDUCTION`), `GraphValidator.kt` (`GraphError` baru), `GraphValidatorTest.kt`, `NodeTypeTest.kt`

**Interfaces:**
- Produces:
  - `class PcmCacheReader(file: File) : AutoCloseable { val frames: Long; val channels: Int; fun read(left: FloatArray, right: FloatArray, count: Int): Int }` (−1 bila habis; kanal mono mengisi R dengan salinan L). Memvalidasi header seperti `ChunkedFileSource::open`.
  - `class PcmCacheWriter(file: File, channels: Int) : AutoCloseable { fun write(left: FloatArray, right: FloatArray?, count: Int); fun finish(); fun abort() }`: menulis ke `<file>.tmp`, header diisi saat `finish()` (jumlah frame di-backpatch) lalu rename atomik; `abort()` menghapus `.tmp`; `close()` tanpa `finish()` sama dengan `abort()`.
  - `NodeType.NOISE_REDUCTION(40, params = [modelIndex 1 (0..4), attenuationLimitDb 30 (0..60), wetMix 1 (0..1)], maxInputs = 1)` bertanda Kotlin-only (tidak dikirim ke mesin). `modelIndex` = urutan `DenoiserModel` di `:app`: `GTCRN_SIMPLE`, `DPDFNET_BASELINE`, `DPDFNET2_48K`, `DPDFNET8_16K`, `MF2_48K_INT8`.
  - `GraphError` baru: `NR_NOT_ON_SOURCE`, `NR_DUPLICATE`, `SOURCE_SHARED_WITH_NR`.
  - `data class NoiseReductionRequest(val modelIndex: Int, val attenuationLimitDb: Float, val wetMix: Float)`; `data class EnginePlan(val graph: GraphSpec, val noiseReduction: NoiseReductionRequest?)`; `object EnginePlanner { fun plan(spec: GraphSpec): EnginePlan }` melempar `IllegalArgumentException` bila `GraphValidator.validate` tidak kosong. `plan` membuang node Noise Reduction dan menyambung `SOURCE` langsung ke tujuannya (slot dipertahankan); node yang dibypass tetap dibuang (Noise Reduction yang di-bypass berarti `noiseReduction == null`).
- Konsumen: `GraphCodec.encode` menolak `NOISE_REDUCTION` (`require`).

- [ ] **Step 1: Tulis tes yang gagal.**
  - `reader_reads_what_writer_wrote`: tulis 100 000 frame stereo dengan pola, baca per 4096 dan per 1; semua sama. Mono: R = L.
  - `writer_is_atomic`: sebelum `finish()` berkas tujuan tidak ada; setelah `abort()` tidak ada `.tmp`; `finish()` kedua kali aman; dua writer ke path yang sama tidak saling merusak setelah `finish`.
  - `reader_rejects_bad_files`: magic salah, versi salah, terpotong, kanal 3.
  - `PcmCache.write` lama dan `PcmCacheWriter` menghasilkan berkas identik bit.
  - Validator: `NR_NOT_ON_SOURCE` (node Noise Reduction mengambil masukan bukan dari `SOURCE`), `NR_DUPLICATE` (dua node), `SOURCE_SHARED_WITH_NR` (`SOURCE` juga masuk ke node lain) (Review Focus 8). Graf `SOURCE → NR → GAIN → OUTPUT` valid.
  - `planner_removes_nr_and_rewires`: hasil `plan` tidak memuat tipe 40, `SOURCE` terhubung ke `GAIN`, `GraphValidator.validate` hasilnya kosong, `noiseReduction` terisi. Tanpa NR → `noiseReduction == null`, graf identik. NR yang dibypass → `null`.
  - `codec_rejects_noise_reduction`.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan.** `PcmCache.write` memakai `PcmCacheWriter` di dalamnya (perilaku tetap).
- [ ] **Step 4: Jalankan, pastikan lulus.** `:engine:testDebugUnitTest` dan `ctest` (tidak berubah).
- [ ] **Step 5: Commit** `feat(engine): cache PCM streaming dan node Noise Reduction di model graf Kotlin`.

---

### Task 11: Render Noise Reduction di `:app`

**Files:**
- Create: `app/src/main/java/id/voca/audio/core/audio/NoiseReductionRenderer.kt`, `SherpaDenoiseAdapter.kt`, `MossFormerDenoiseAdapter.kt`, `app/src/test/java/id/voca/audio/core/audio/NoiseReductionRendererTest.kt`

**Interfaces:**
- Consumes: `PcmCacheReader`, `PcmCacheWriter`, `NoiseReductionRequest` (Task 10), `SampleSource`/`SampleSink` dari `:dsp`, `SherpaSpeechDenoiser.denoiseStreaming`, `MossFormerSpeechDenoiser.denoise`, `StudioMemoryGuard`.
- Produces:
  - `interface SpeechDenoiseEngine { fun denoise(source: SampleSource, sink: SampleSink, request: NoiseReductionRequest, totalSamples: Long, onProgress: (Float) -> Unit, checkCancelled: () -> Unit): SpeechDenoiseResult }` dan `sealed interface SpeechDenoiseResult { object Success; data class Failure(val reason: UiText) }`.
  - `sealed interface NoiseReductionOutcome { data class Success(val cacheFile: File, val frames: Long, val cacheHit: Boolean); data class Failure(val reason: UiText) }`.
  - `class NoiseReductionRenderer(private val engine: SpeechDenoiseEngine, private val cacheDir: File)`: `fun cacheFileFor(source: File, request: NoiseReductionRequest): File` (nama dari hash jalur + `lastModified` + panjang berkas + parameter permintaan) dan `suspend fun render(source: File, request: NoiseReductionRequest, onProgress: (Float) -> Unit): NoiseReductionOutcome`. Alur: baca FXPC → `mid` mono → `engine.denoise` → tulis dual-mono lewat `PcmCacheWriter`; cache yang sudah ada dan lebih baru dari sumber dipakai (`cacheHit = true`) tanpa memanggil `engine`.

- [ ] **Step 1: Tulis tes yang gagal** (JVM, `SpeechDenoiseEngine` palsu).
  - `downmixes_to_mid_and_writes_dual_mono`: sumber stereo L ≠ R; palsu merekam masukan yang diterimanya = `(L+R)/2`; berkas keluaran memiliki jumlah frame sama dan `L == R` (R4).
  - `cache_hit_skips_engine`: render kedua kali dengan sumber tak berubah memanggil `engine` 0 kali dan `cacheHit == true`.
  - `cache_invalidated_when_source_or_request_changes`: ubah isi sumber (panjang atau `lastModified`) atau `wetMix`/model → nama cache berbeda, `engine` dipanggil lagi (Review Focus 7).
  - `failure_leaves_no_cache`: palsu mengembalikan `Failure` → hasil `Failure`, tidak ada berkas cache maupun `.tmp`.
  - `cancel_removes_partial`: `checkCancelled` melempar `CancellationException` di tengah → pengecualian diteruskan, tidak ada `.tmp`.
  - `empty_and_short_sources`: sumber 0 frame → `Failure` jelas atau `Success(frames=0)` yang konsisten (tentukan dan tes); sumber 100 frame lolos.
  - `progress_is_monotonic_and_ends_at_one`.
- [ ] **Step 2: Jalankan, pastikan gagal.** `./gradlew --no-daemon :app:testDebugUnitTest --tests '*NoiseReductionRendererTest*'`.
- [ ] **Step 3: Implementasikan** `NoiseReductionRenderer` (blok 1 detik untuk membaca dan menulis; memori O(blok)) dan dua adaptor. Adaptor Sherpa memetakan `NoiseReductionRequest` ke `DenoiseOptions` (`DenoiserModel.entries[modelIndex]`, batas atenuasi hanya untuk backend DPDFNet seperti pipeline v1) dan memanggil `denoiseStreaming`. Adaptor MossFormer memuat seluruh sumber ke memori hanya bila `StudioMemoryGuard` mengizinkan (`Failure` jelas bila tidak), lalu memakai `MossFormerSpeechDenoiser.denoise`. Bila sumber bukan 48 kHz, `PcmCacheReader` sudah menolak (format cache memang 48 kHz).
- [ ] **Step 4: Jalankan, pastikan lulus.** `:app:testDebugUnitTest` penuh dan `:app:lintDebug`.
- [ ] **Step 5: Commit** `feat(app): render Noise Reduction ke cache PCM sebagai node offline`.

---

### Task 12: Perbaikan tipe foreground service (#104)

**Files:**
- Modify: `app/src/main/java/id/voca/audio/core/audio/StudioProcessingService.kt`
- Test: tes unit untuk pemilih tipe (jika dapat diisolasi), selebihnya verifikasi di HP

**Interfaces:**
- Produces: fungsi murni `internal fun foregroundTypeFor(sdkInt: Int): Int` yang mengembalikan `MEDIA_PROCESSING or DATA_SYNC` di API 35 ke atas, `DATA_SYNC` di API 29 sampai 34, dan 0 di bawahnya; `StudioProcessingService` memanggil `Service.startForeground(id, notification, type)` langsung (bukan `ServiceCompat`) di API 35 ke atas.

- [ ] **Step 1: Tulis tes yang gagal.** `foregroundTypeFor(26) == 0`, `(29) == DATA_SYNC`, `(34) == DATA_SYNC`, `(35) == MEDIA_PROCESSING or DATA_SYNC`, `(36)` sama.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan.** Di API 35 ke atas panggil `startForeground` langsung dengan tipe di atas, dengan komentar kenapa `ServiceCompat` dilewati (memotong bit `0x2000`). Android 10 sampai 14 tetap `dataSync`. Tombol batal dan `onTimeout` tidak diubah.
- [ ] **Step 4: Jalankan tes JVM.** `:app:testDebugUnitTest`.
- [ ] **Step 5: Verifikasi di HP** (minta izin sebelum `adb install` debug APK; app belum terpasang di HP uji, jadi tidak ada data yang tertimpa, tetapi tanyakan dulu). Jalankan pemrosesan Studio, lalu `adb shell dumpsys activity services app.project.kel2 | grep types`. Expected: `types=0x00002001`. Catat hasil, atau catat belum diuji bila izin tidak diberikan. Pasang kembali ke keadaan semula (uninstall) bila dipasang oleh sesi ini.
- [ ] **Step 6: Commit** `fix(app): tipe foreground service mediaProcessing tidak lagi terpotong ServiceCompat`.

---

### Task 13: Verifikasi akhir, review akhir, dan dokumen vault

**Files:**
- Modify: `VOCA-Vault/03-Execution/06-Roadmap-V2.md` (status Tahap 2), `VOCA-Vault/02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2.md` (daftar node, alur Noise Reduction, AutoLevel), `VOCA-Vault/02-Architecture/04-Spesifikasi-DSP-dan-Noise-Reduction.md` (pemetaan v1 ke node), `VOCA-Vault/06-Project-Management/02-Decision-Log.md` (keputusan baru bila ada), `VOCA-Vault/README.md`

- [ ] **Step 1: Jalankan seluruh tes.** `ctest` di tiga konfigurasi; `./gradlew --no-daemon :dsp:test :engine:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :engine:assembleRelease :app:assembleRelease`; `scripts/check_engine_16kb.sh` pada AAR rilis dan `scripts/check_sherpa_16kb.sh`. Expected: semua hijau, tanpa pengecualian 16 KB. Bandingkan jumlah simbol JNI dengan jumlah `external fun`.
- [ ] **Step 2: Tes perangkat penuh** (minta izin): `:engine:connectedDebugAndroidTest`. Expected: seluruh tes lulus termasuk paritas rantai tiga preset. Catat statistik beban dari logcat (rata-rata dan puncak per callback untuk graf preset penuh 9 node di buffer 2×, xrun 0).
- [ ] **Step 3: Beban graf preset di HP.** Tambah tes perangkat `presetGraphRunsWithoutXruns` (graf `StudioPresets.graph(PODCAST_WARM)`, 10 detik, buffer 2× burst, pemutaran sungguhan) dan catat hasilnya. Gate: xrun 0 dan rata-rata di bawah 25% anggaran callback.
- [ ] **Step 4: Noise Reduction dengan model nyata (opsional, butuh izin).** Bila diizinkan: pasang debug APK, salin satu model ringan (GTCRN) ke `files/models/` lewat `run-as` setelah memeriksa SHA-256 terhadap `AiModelCatalog`, jalankan adaptor pada rekaman 30 detik, dengarkan hasilnya, dan catat waktu proses. Bila tidak dilakukan, catat di vault bahwa adaptor Sherpa dan MossFormer belum diuji dengan model nyata.
- [ ] **Step 5: Review akhir independen.** `review-package` dari baseline Tahap 2 sampai `HEAD`, agent `reviewer` (Opus, high), dengan Review Focus di atas. Nilai ulang temuan; perbaiki Critical dan Important dengan tes yang gagal dulu; minor masuk ledger.
- [ ] **Step 6: Perbarui vault** dengan hasil yang benar-benar dijalankan, ruling, dan batas verifikasi (bedakan terukur dan dugaan). Tulis tanpa kata ganti orang pertama.
- [ ] **Step 7: Commit dan push.** `docs(vault): hasil verifikasi Tahap 2 port DSP dan Noise Reduction`. Pastikan CI hijau.
