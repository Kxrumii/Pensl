---
title: "Rencana implementasi Tahap 1: mesin audio inti `:engine`"
type: plan
status: draft
updated: 2026-12-22
tags: [voca, v2, tahap-1, engine, cpp, oboe, rencana]
---

# Rencana implementasi Tahap 1: mesin audio inti `:engine`

> **Untuk pekerja agentik:** WAJIB pakai `superpowers:subagent-driven-development` atau `superpowers:executing-plans` untuk menjalankan rencana ini task demi task. Langkah memakai kotak centang (`- [ ]`).

**Tujuan:** modul `:engine` produksi yang menjalankan graf node stereo dalam dua mode (real-time lewat Oboe dan offline untuk ekspor) dengan satu kode render, sehingga pratinjau dan ekspor identik dan graf bisa diganti tanpa klik.

**Arsitektur:** inti C++17 tanpa ketergantungan Android (`engine_core`) yang bisa dites di komputer lewat CMake dan `ctest`. Di atasnya ada lapisan Android: output Oboe dan JNI. Kotlin memegang model graf, validasi, dan API publik. Satu fungsi `EngineCore::renderBlock` dipakai callback Oboe dan renderer offline.

**Tech Stack:** C++17, NDK 29.0.14206865, CMake 3.22.1, Oboe 1.11.2 (prefab), Kotlin, AGP 9.3.3, JUnit 4, tes C++ dengan harness buatan sendiri.

**Spec:** [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]], [[02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2]], hasil ukur di [[02-Architecture/08-Hasil-Spike-Mesin-Real-Time]]. Keputusan D-070 sampai D-077.

## Global Constraints

- Semua kerja di branch `v2/audio-editor`. Tanpa issue dan PR. `main` tidak diubah. Commit memakai path eksplisit (`git add -- <path>`), tidak pernah menyertakan `AGENTS.md`.
- Judul commit menyebut apa perubahannya, tanpa kata ganti orang pertama. Komentar kode dan dokumen berbahasa Indonesia, istilah teknis tetap Inggris.
- Internal: **48 000 Hz**, stereo float, blok maksimum **1024 frame**. Sumber mono di-upmix. Sumber harus sudah 48 kHz (resampling ada di pipeline impor Tahap 4).
- Callback audio: tanpa alokasi heap, kunci (mutex), I/O, atau JNI. Flush-to-zero (`ScopedFlushToZero`) aktif di **setiap** thread yang memanggil `renderBlock` (callback Oboe, renderer offline, dan tes host), supaya hasil real-time dan offline sama. Tanpa `shared_ptr` yang disalin atau dilepas di thread audio. Struktur yang dipakai thread audio (graf, sumber) diserahkan lewat pointer mentah atomik dan dibebaskan di thread kontrol lewat antrean pensiun. Di callback tidak boleh memanggil metode kueri stream (`getXRunCount`, `getTimestamp`, `getFramesRead`); xrun dibaca dari thread kontrol.
- Determinisme: kode `engine_core` dikompilasi dengan `-ffp-contract=off` dan tanpa `-ffast-math`, supaya tes identik-bit antar ukuran blok tidak dipatahkan oleh FMA yang berbeda di badan vektor dan ekor skalar.
- NDK `29.0.14206865`, CMake `3.22.1`, Oboe `1.11.2`. Build debug tetap `-O3` untuk kode native. Semua `.so` harus sejajar 16 KB (`0x4000`).
- **Tanpa dependency baru** di Tahap 1: tanpa GoogleTest, tanpa pustaka JSON. Dependency baru butuh izin.
- Konstanta: crossfade ganti graf **960 frame** (20 ms), ramp parameter **480 frame** (10 ms), antrean pesan parameter **1024**, chunk file **8192 frame**, ring **16 chunk**, prebuffer **4 chunk**.
- Tes di HP: minta izin dulu sebelum `adb install` atau `connectedAndroidTest`. Uji hanya di Infinix X6871 lewat `adb`, tidak di emulator. Tes `:engine` memakai paket sendiri (`id.voca.engine.test`), jadi data VOCA (`app.project.kel2`) tidak tersentuh. Kembalikan pengaturan HP yang diubah.
- Di luar lingkup Tahap 1: efek selain Gain, Pan, Mix, Delay; port DSP v1; Noise Reduction; UI; Room; encoder format; resampler.

## Review Focus

Masukan atau kondisi yang tidak disebut spek tapi paling mungkin merusak pemakaian nyata. Tiap baris punya tes di task pemiliknya.

1. **Parameter NaN, tak hingga, atau di luar rentang** (dari UI atau preset rusak) harus dijepit atau diganti default, bukan menghasilkan NaN di keluaran (Task 2 dan 3).
2. **Ganti graf berturut-turut cepat** (10 kali dalam 100 ms) tidak boleh bocor memori, crash, atau klik (Task 5).
3. **Sumber lebih pendek dari satu blok, kosong (0 frame), atau mono** harus tetap menghasilkan keluaran benar dan selesai (Task 6 dan 7).
4. **Seek di luar rentang dan loop tidak valid** (`start >= end`, negatif, melewati akhir) dijepit atau ditolak, tidak crash (Task 6).
5. **Ekspor dibatalkan di tengah atau disk penuh** menghasilkan status jelas dan tidak meninggalkan berkas setengah jadi (Task 7).
6. **Sumber diganti saat playback berjalan** (pengguna memilih file lain) tidak boleh crash atau bocor (Task 5).
7. **Headphone atau Bluetooth dicabut dan dipasang** saat playback: stream dibuka ulang, posisi dan graf bertahan (Task 9 dan 10).

Latar belakang tiap butir tambahan ada di [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]].

---

## Struktur berkas

Semua jalur relatif ke akar repo. Kode native di `engine/src/main/cpp/`.

| Berkas | Tanggung jawab |
|---|---|
| `engine/build.gradle.kts` | modul library Android, NDK, CMake, prefab Oboe |
| `cpp/CMakeLists.txt` | target `engine_core` (statik), `engine` (shared, Android), `engine_tests` (host) |
| `cpp/core/constants.h`, `smoothed_value.h`, `spsc_queue.h`, `param_util.h` | primitif real-time |
| `cpp/graph/graph_desc.{h,cpp}` | `GraphDesc`, validasi, decode dari array JNI |
| `cpp/graph/node.h`, `node_registry.{h,cpp}`, `nodes/{gain,pan,mix,delay}.{h,cpp}` | antarmuka node, pabrik, node Tahap 1 |
| `cpp/graph/compiled_graph.{h,cpp}` | urutan topologis, pemangkasan, kompensasi latensi, bypass per node |
| `cpp/engine/engine_core.{h,cpp}` | `renderBlock`, transport, ganti graf, pesan parameter, meter, capture |
| `cpp/io/pcm_cache.h`, `chunked_file_source.{h,cpp}` | format cache PCM dan sumber file dengan thread pembaca |
| `cpp/offline/offline_renderer.{h,cpp}`, `wav_float_sink.{h,cpp}` | render offline dan penulis WAV float |
| `cpp/io/oboe_output.{h,cpp}`, `jni/engine_jni.cpp` | hanya build Android |
| `cpp/tests/*` | harness dan tes C++ |
| `engine/src/main/kotlin/id/voca/engine/*` | `NodeType`, `GraphSpec`, `GraphValidator`, `GraphCodec`, `PcmCache`, `NativeEngine`, `AudioEngine`, `OfflineExport` |
| `engine/src/test/kotlin/...`, `engine/src/androidTest/kotlin/...` | tes JVM dan tes di HP |

Modul `:spike` tidak disentuh. Ia dihapus setelah efek-efeknya diport di Tahap 3.

---

### Task 1: Modul `:engine`, harness tes host, dan CI

**Files:**
- Create: `engine/build.gradle.kts`, `engine/src/main/AndroidManifest.xml`, `engine/src/main/cpp/CMakeLists.txt`, `engine/src/main/cpp/tests/test_harness.h`, `engine/src/main/cpp/tests/test_main.cpp`, `engine/src/main/cpp/tests/smoke_test.cpp`, `engine/src/main/cpp/core/constants.h`
- Modify: `settings.gradle.kts` (tambah `include(":engine")`), `gradle/libs.versions.toml` (alias plugin `android-library`), `build.gradle.kts` (`alias(libs.plugins.android.library) apply false`), `.github/workflows/android-ci.yml`

**Interfaces:**
- Produces: macro `TEST(name)`, `CHECK(cond)`, `CHECK_EQ(a,b)`, `CHECK_NEAR(a,b,eps)` di `test_harness.h`. Konstanta `engine::kSampleRate=48000`, `kMaxBlock=1024`, `kMaxMixInputs=4`, `kCrossfadeFrames=960`, `kParamRampFrames=480` di `core/constants.h`. Opsi CMake `ENGINE_BUILD_TESTS` (host) dan `ENGINE_SANITIZE` (`address,undefined` atau `thread`).

- [ ] **Step 1: Tulis tes asap.** `smoke_test.cpp` berisi `TEST(smoke_constants)` yang memeriksa `kSampleRate == 48000` dan `kMaxBlock == 1024`.
- [ ] **Step 2: Jalankan, pastikan gagal.** `cmake -S engine/src/main/cpp -B build/engine-host -DENGINE_BUILD_TESTS=ON && cmake --build build/engine-host` gagal karena berkas belum ada.
- [ ] **Step 3: Buat harness, konstanta, dan CMake.** `CMakeLists.txt`: target statik `engine_core` (daftar sumber nanti bertambah), `-O3 -Wall -Wextra -ffp-contract=off` (tanpa `-ffast-math`), `CMAKE_CXX_FLAGS_DEBUG "-O3"`; jika `ANDROID`, `find_package(oboe REQUIRED CONFIG)` dan target shared `engine` dari `jni/*.cpp` + `io/oboe_output.cpp`; jika `ENGINE_BUILD_TESTS`, target `engine_tests` dari `tests/*.cpp`, tautkan `Threads::Threads`, `add_test(NAME engine_tests COMMAND engine_tests)`, dan terapkan `-fsanitize=${ENGINE_SANITIZE}` bila diisi. Harness mencetak nama tes yang gagal dan mengembalikan kode keluar non-nol.
- [ ] **Step 4: Buat modul Gradle.** Plugin `com.android.library`, `namespace = "id.voca.engine"`, `compileSdk = 36`, `minSdk = 26`, `ndkVersion = "29.0.14206865"`, `externalNativeBuild.cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" }`, argumen `-DANDROID_STL=c++_shared`, `buildFeatures { prefab = true }`, dependensi `libs.oboe`, `libs.kotlinx.coroutines.core`, `testImplementation(libs.junit)`, `androidTestImplementation(libs.androidx.junit)`. ABI: `arm64-v8a`, `armeabi-v7a`, `x86_64`. Sumber Kotlin di `src/main/kotlin`.
- [ ] **Step 5: Jalankan, pastikan lulus.** `ctest --test-dir build/engine-host --output-on-failure` → `100% tests passed`. Lalu `./gradlew --no-daemon :engine:assembleDebug` → `BUILD SUCCESSFUL` (JNI belum ada; target `engine` boleh memuat satu berkas stub `jni/engine_jni.cpp` kosong).
- [ ] **Step 6: Tambah langkah CI** sebelum "Run Unit Tests": `cmake ... -DENGINE_BUILD_TESTS=ON -DENGINE_SANITIZE=address,undefined`, build, `ctest`; dan tambahkan `:engine:testDebugUnitTest` ke perintah tes Gradle. Jangan tambahkan `:engine:assembleDebug` ke CI dulu.
- [ ] **Step 7: Commit dan push.** `git add -- engine settings.gradle.kts gradle/libs.versions.toml build.gradle.kts .github/workflows/android-ci.yml`, pesan `feat(engine): modul :engine dengan harness tes host dan langkah CI`. Setelah push, pastikan CI hijau. Bila `:engine:testDebugUnitTest` memicu unduhan NDK di CI dan gagal, keluarkan dari CI dan catat sebagai batas.

---

### Task 2: Primitif real-time

**Files:**
- Create: `core/smoothed_value.h`, `core/spsc_queue.h`, `core/param_util.h`, `core/denormal.h`
- Test: `tests/primitives_test.cpp`

**Interfaces:**
- Produces:
  - `class SmoothedValue { void reset(float v); void setTarget(float v, int rampFrames = kParamRampFrames); float next(); bool isRamping() const; float target() const; }` ramp linear per sampel.
  - `template <class T, size_t N> class SpscQueue { bool push(const T&); bool pop(T&); }`, `N` pangkat dua, menampung `N-1` item, aman untuk satu produsen dan satu konsumen.
  - `float sanitizeParam(float v, float min, float max, float def)`: NaN → `def`, ±tak hingga dan nilai di luar rentang → dijepit.
  - `class ScopedFlushToZero { ScopedFlushToZero(); ~ScopedFlushToZero(); }` di `core/denormal.h`: menyalakan flush-to-zero di thread pemanggil dan mengembalikan nilai register semula saat keluar. arm64: bit 24 FPCR; x86: FTZ dan DAZ di MXCSR; arsitektur lain: tidak berbuat apa-apa.

- [ ] **Step 1: Tulis tes yang gagal.**
  - `smoothed_reaches_target_in_ramp`: `reset(0)`, `setTarget(1, 480)`, 480 kali `next()` → nilai akhir tepat `1.0f`, tiap langkah `<= 1/480 + 1e-6`, tidak pernah turun.
  - `smoothed_retarget_mid_ramp_continues`: ganti target di tengah ramp, selisih `next()` pertama sesudahnya `<= |Δ|/ramp + 1e-6`.
  - `spsc_capacity_and_order`: dorong sampai `push` mengembalikan `false` (tepat `N-1` item), lalu `pop` menghasilkan urutan yang sama.
  - `spsc_two_threads`: produsen mendorong 1 000 000 integer berurutan, konsumen menerima semuanya berurutan (dijalankan juga di bawah `ENGINE_SANITIZE=thread` di Task 5).
  - `sanitize_param`: `NaN → def`, `+inf → max`, `-inf → min`, `-5` dengan rentang `[0,1]` → `0`.
  - `scoped_ftz_flushes_denormals_and_restores`: di dalam lingkup, `volatile float d = 1e-39f; d * 0.5f` bernilai `0`; setelah lingkup berakhir nilai yang sama menghasilkan bilangan denormal bukan nol (flag dikembalikan). Dijalankan di thread terpisah supaya tidak memengaruhi tes lain.
- [ ] **Step 2: Jalankan, pastikan gagal** (header belum ada).
- [ ] **Step 3: Implementasikan** tiga header di atas. `SmoothedValue` menghitung kenaikan tetap `(target - current) / frames` saat target diset; `SpscQueue` memakai indeks atomik `acquire/release` dengan jarak cache-line antar indeks.
- [ ] **Step 4: Jalankan, pastikan lulus.** `ctest` hijau.
- [ ] **Step 5: Commit** `feat(engine): primitif real-time (SmoothedValue, SpscQueue, sanitizeParam, ScopedFlushToZero)`.

---

### Task 3: Deskripsi graf, validasi, dan node Tahap 1

**Files:**
- Create: `graph/graph_desc.{h,cpp}`, `graph/node.h`, `graph/node_registry.{h,cpp}`, `graph/nodes/gain.{h,cpp}`, `pan.{h,cpp}`, `mix.{h,cpp}`, `delay.{h,cpp}`
- Test: `tests/graph_desc_test.cpp`, `tests/nodes_test.cpp`

**Interfaces:**
- Produces (di `graph_desc.h`):
  - `enum NodeType : int32_t { kSource = 0, kOutput = 1, kGain = 10, kPan = 11, kMix = 12, kDelay = 13 }`.
  - `struct NodeDesc { int32_t id; int32_t type; bool bypass; std::vector<float> params; }`, `struct EdgeDesc { int32_t from; int32_t to; int32_t slot; }`, `struct GraphDesc { std::vector<NodeDesc> nodes; std::vector<EdgeDesc> edges; }`.
  - `enum class GraphError { Ok, DuplicateId, UnknownNode, NeedOneSource, NeedOneOutput, Cycle, TooManyInputs, SlotInUse, BadSlot, BadParamCount, BadEncoding }`.
  - `GraphError validateGraph(const GraphDesc&)` dan `GraphError decodeGraph(const int32_t* ints, int nInts, const float* floats, int nFloats, GraphDesc& out)`.
  - Tata letak penyandian (Kotlin `GraphCodec` menulis yang sama): `ints = [1 /*versi layout*/, nodeCount, edgeCount, lalu per node: id, type, bypass(0/1), paramCount, lalu per edge: from, to, slot]`, `floats` = semua parameter node digabung berurutan.
- Produces (di `node.h` dan `node_registry.h`):
  - `class Node { virtual int paramCount() const = 0; virtual void setParam(int index, float value) = 0; virtual void prepare() = 0; virtual void reset() = 0; virtual int latencyFrames() const { return 0; } virtual int tailFrames() const { return 0; } virtual void process(const StereoIn* inputs, int inputCount, StereoOut out, int frames) = 0; }` dengan `struct StereoIn { const float* l; const float* r; }`, `struct StereoOut { float* l; float* r; }`.
  - `struct NodeInfo { int paramCount; std::vector<float> defaults, mins, maxs; int maxInputs; }`, `const NodeInfo* nodeInfo(int type)`, `std::unique_ptr<Node> createNode(int type)`, `void registerNodeType(int type, NodeInfo, std::function<std::unique_ptr<Node>()>)` (untuk node uji).
- Aturan: `kSource` tanpa masukan; `kOutput` tepat satu masukan (slot 0); node lain satu masukan kecuali `kMix` (hingga 4, slot 0 sampai 3); tepat satu `kSource` dan satu `kOutput`; id unik; tanpa siklus. Masukan yang tidak tersambung diperlakukan sebagai senyap.
- Parameter (urutan, default, rentang): Gain `[gainDb 0 (-60..24)]`; Pan `[pan 0 (-1..1)]`; Mix `[gain0..gain3, semuanya 1 (0..2)]`; Delay `[timeMs 300 (1..2000), feedback 0.35 (0..0.95), mix 0.3 (0..1)]`.

- [ ] **Step 1: Tulis tes validasi/decode yang gagal.** `validate_rejects_duplicate_ids` (`DuplicateId`), `validate_rejects_cycle` (Gain A → Gain B → A) → `Cycle`, `validate_rejects_two_sources` → `NeedOneSource`, `validate_rejects_mix_with_5_inputs` → `TooManyInputs`, `validate_rejects_slot_used_twice` → `SlotInUse`, `validate_rejects_wrong_param_count` → `BadParamCount`, `validate_accepts_unconnected_output` → `Ok`, `decode_roundtrip` (graf contoh disandikan manual lalu didecode sama persis), `decode_rejects_truncated_arrays` → `BadEncoding`, `decode_rejects_unknown_layout_version` → `BadEncoding`.
- [ ] **Step 2: Tulis tes node yang gagal.**
  - `gain_minus_6_02_db_halves_signal`: setelah ramp, keluaran = `0.5 * masukan` (toleransi `1e-4`); `gain_0_db_is_bit_exact`: keluaran identik bit dengan masukan.
  - `pan_law`: `pan=0.5` → gain L `0.70711`, R `1.0` (toleransi `1e-5`); `pan=-1` → R `0`; `pan=0` → keduanya `1.0`. Rumus: `gL = cos(max(0,p)·π/2)`, `gR = cos(max(0,-p)·π/2)`.
  - `mix_sums_inputs_with_gains`: dua masukan dengan gain `(1, 0.5)`; slot tak tersambung dianggap senyap.
  - `delay_impulse_train`: impuls di frame 0, `timeMs=10, feedback=0.5, mix=1` → keluaran `1.0` di frame 480, `0.5` di 960, `0.25` di 1440 (toleransi `1e-6`); `mix=0` → keluaran = masukan.
  - `delay_tail_frames`: `timeMs=10, feedback=0.5` → `tailFrames() == 7680`. Rumus: `delayFrames * (ceil(ln(10^-4.5) / ln(feedback)) + 1)`, `feedback=0` → `delayFrames`, batas atas `10 * 48000`.
  - `node_params_sanitized`: `setParam` dengan NaN, `+inf`, `-1e9` pada tiap node tidak pernah menghasilkan keluaran NaN atau inf (Review Focus 1).
  - `nodes_are_block_size_invariant`: tiap node memproses sinyal acak yang sama dengan ukuran blok 1, 7, 64, 480, 1024 → keluaran identik bit.
- [ ] **Step 3: Jalankan, pastikan semuanya gagal.**
- [ ] **Step 4: Implementasikan** `graph_desc`, `node_registry` (tabel `NodeInfo` per tipe, `registerNodeType` untuk tes), dan empat node. Parameter kontinu diratakan lewat `SmoothedValue` per sampel (bukan per blok) supaya hasil tidak bergantung ukuran blok. Delay memakai dua jalur circular buffer yang dialokasikan di `prepare()` (maksimum 2000 ms), baca dengan interpolasi linear. Setiap `setParam` memanggil `sanitizeParam` dengan `mins/maxs/defaults` dari `NodeInfo`.
- [ ] **Step 5: Jalankan, pastikan lulus.**
- [ ] **Step 6: Commit** `feat(engine): deskripsi graf, validasi, dan node Gain, Pan, Mix, Delay`.

---

### Task 4: Kompilasi graf dan eksekutor

**Files:**
- Create: `graph/compiled_graph.{h,cpp}`
- Test: `tests/compiled_graph_test.cpp`

**Interfaces:**
- Consumes: `GraphDesc`, `validateGraph`, `createNode`, `Node` (Task 3).
- Produces:
  - `class CompiledGraph { static std::unique_ptr<CompiledGraph> compile(const GraphDesc&, GraphError* err); void reset(); void process(const float* srcL, const float* srcR, float* outL, float* outR, int frames); int latencyFrames() const; int tailFrames() const; bool setParam(int nodeId, int index, float value); bool setNodeBypass(int nodeId, bool bypass); }` dengan `frames <= kMaxBlock`.
  - `latencyFrames()` = latensi kumulatif terbesar menuju Output. `tailFrames()` = jumlah ekor node terbesar di sepanjang jalur terpanjang (penjumlahan ekor sepanjang jalur seri).
- Perilaku: urutan topologis; node yang tidak bisa mencapai Output dipangkas (tidak diproses); cabang paralel yang latensinya lebih kecil diberi `DelayLine` kompensasi di masukan Mix supaya sejajar; node dengan `bypass` meneruskan masukannya lewat crossfade 480 frame, dengan jalur bypass diberi tunda sebesar latensi node itu; Output tanpa masukan menghasilkan senyap. Semua buffer dialokasikan di `compile()`.

- [ ] **Step 1: Tulis tes yang gagal.** Memakai node uji yang didaftarkan lewat `registerNodeType`: `LookaheadNode(N)` (tunda `N` frame dan melaporkan `latencyFrames() == N`) dan `CountingNode` (menghitung pemanggilan `process`).
  - `chain_of_two_gains`: Source → Gain(-6.0206) → Gain(-6.0206) → Output: keluaran `0.25 * masukan` (toleransi `1e-4`).
  - `fanout_into_mix`: Source → GainA → Mix[0], Source → GainB → Mix[1] → Output: keluaran `a·x + b·x`.
  - `latency_compensation_aligns_branches`: cabang 1 `Lookahead(240)`, cabang 2 langsung ke Mix; impuls di frame 0 → dua impuls jatuh di frame 240 (jumlah `2.0`), `latencyFrames() == 240`.
  - `unreachable_nodes_are_pruned`: `CountingNode` yang tidak tersambung ke Output dipanggil `0` kali.
  - `output_without_input_is_silent`: keluaran nol persis.
  - `compile_rejects_cycle`: mengembalikan `nullptr` dan `GraphError::Cycle`.
  - `bypass_node_passes_input_after_ramp`: keluaran = masukan setelah 480 frame; selama ramp tidak ada lonjakan antar-sampel `> 0.04` pada sinus 440 Hz amplitudo 0.5.
  - `bypass_keeps_latency_alignment`: node `Lookahead(240)` di-bypass → keluaran tetap tertunda 240 frame.
  - `graph_is_block_size_invariant`: graf gabungan (Gain, Pan, Delay, Mix) diproses dengan ukuran blok 1, 7, 480, 1024 → keluaran identik bit.
  - `tail_frames_sums_serial_path`: dua Delay seri → `tailFrames()` = jumlah ekor keduanya.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** `CompiledGraph::compile` dengan algoritma Kahn untuk urutan topologis dan pencarian jangkauan mundur dari Output untuk pemangkasan. Perhitungan latensi dilakukan satu lintasan dalam urutan topologis.
- [ ] **Step 4: Jalankan, pastikan lulus.**
- [ ] **Step 5: Commit** `feat(engine): kompilasi graf dengan pemangkasan, kompensasi latensi, dan bypass per node`.

---

### Task 5: `EngineCore` (render, transport, ganti graf, parameter, meter)

**Files:**
- Create: `engine/engine_core.{h,cpp}`
- Test: `tests/engine_core_test.cpp`

**Interfaces:**
- Consumes: `CompiledGraph`, `GraphDesc`, `SpscQueue`, `SmoothedValue`.
- Produces:
  - `class AudioSource { virtual int64_t totalFrames() const = 0; virtual int read(float* l, float* r, int frames) = 0; virtual void seek(int64_t frame) = 0; virtual void setLoop(int64_t start, int64_t end) = 0; virtual void clearLoop() = 0; virtual bool eof() const = 0; virtual int64_t position() const = 0; virtual void setBlocking(bool) = 0; }`. `read` mengembalikan jumlah frame yang tersedia (boleh kurang dari diminta); `class MemorySource : AudioSource` untuk tes.
  - `class EngineCore { bool setGraph(const GraphDesc&, GraphError* err); void setSource(std::unique_ptr<AudioSource>); bool setParam(int nodeId, int index, float v); bool setNodeBypass(int nodeId, bool b); void setGlobalBypass(bool b); void play(); void pause(); void seek(int64_t frame); void setLoop(int64_t start, int64_t end); void clearLoop(); void renderBlock(float* outL, float* outR, int frames); bool finished() const; int graphLatencyFrames() const; int graphTailFrames() const; Meters meters(); Stats stats() const; void enableCapture(int frames); int readCapture(float* interleaved, int maxFrames); ~EngineCore(); }`.
  - `struct Meters { float peakL, peakR, rmsL, rmsR; }` (puncak sejak pembacaan terakhir, RMS blok terakhir) dan `struct Stats { int64_t callbacks; float avgMicros, maxMicros; int64_t underrunFrames; }`.
- Perilaku:
  - `renderBlock` menerima `frames` berapa pun (termasuk 0, 1, dan lebih dari `kMaxBlock`) dan memecahnya jadi potongan `<= kMaxBlock`. Saat jeda, keluaran senyap dan graf tidak maju.
  - Awal setiap potongan: (1) bila tidak sedang crossfade, ambil graf `pending_` dan mulai crossfade linear 960 frame (graf baru di-`reset()`); (2) kuras antrean pesan parameter dan terapkan ke graf aktif dan graf masuk.
  - Graf lama yang selesai dipakai didorong ke `SpscQueue<CompiledGraph*, 8>` pensiun; thread kontrol menghapusnya di `setGraph` berikutnya dan di destruktor. Bila antrean pensiun penuh, penggantian ditunda (graf tetap di `pending_`). `setGraph` yang menimpa `pending_` yang belum diambil mempensiunkan graf yang ditimpa.
  - `setParam` dan `setNodeBypass` hanya boleh dipanggil dari satu thread kontrol (SPSC); mengembalikan `false` bila antrean penuh.
  - Bypass global: crossfade 960 frame antara keluaran graf dan sumber mentah.
  - Setelah sumber habis (`eof()`), graf terus diberi senyap sampai `graphLatencyFrames() + graphTailFrames()` frame terlewati, lalu `finished()` bernilai `true`. Frame yang kurang karena underrun (bukan `eof`) diisi nol dan dihitung di `underrunFrames`.
  - Sumber: `setSource` menyerahkan kepemilikan lewat pointer atomik `pendingSource_`, diambil di awal potongan berikutnya (posisi dan loop sumber baru dimulai dari nol). Sumber lama didorong ke antrean pensiun dan dibebaskan di thread kontrol. Tidak ada `shared_ptr` yang disalin atau dilepas di thread audio. Sumber yang belum siap menghasilkan senyap dan dihitung sebagai underrun.
  - Setiap pemanggil `renderBlock` (callback Oboe, renderer offline, tes) memasang `ScopedFlushToZero` di thread-nya sendiri; `renderBlock` tidak memasangnya per potongan.
  - Keterbatasan yang diketahui: graf baru mulai dari keadaan kosong, jadi ekor efek graf lama (delay, reverb) terpotong dalam 960 frame crossfade dan buffer kompensasi latensi graf baru mulai kosong. Diterima di Tahap 1 (lihat [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]], bagian Keputusan terbuka) dan dikunci oleh tes di bawah.
  - Capture: bila `enableCapture(n)` dipanggil sebelum `play()`, `renderBlock` menyalin keluaran ke buffer terprealokasi (interleaved) sampai penuh, tanpa alokasi.

- [ ] **Step 1: Tulis tes yang gagal.**
  - `swap_graph_has_no_click`: sinus 440 Hz amplitudo 0.5, graf Gain 0 dB diganti Gain -6.0206 dB di tengah aliran → selisih antar-sampel maksimum `< 0.04` di seluruh keluaran; setelah 960 frame keluaran = `0.5 * masukan` (toleransi `1e-4`).
  - `param_change_has_no_click`: Gain 0 dB → -60 dB lewat `setParam` → selisih antar-sampel maksimum `< 0.04`, dan nilai akhir tercapai dalam 480 frame.
  - `global_bypass_crossfades_without_click`: bypass dinyalakan di tengah aliran → selisih antar-sampel `< 0.04`; setelah 960 frame keluaran identik bit dengan sumber.
  - `rapid_swaps_do_not_leak_or_crash` (Review Focus 2): 10 pemanggilan `setGraph` dalam rentang 100 ms sementara thread lain memanggil `renderBlock` terus-menerus; berjalan bersih di bawah `ENGINE_SANITIZE=address,undefined` dan `thread`, dan graf terakhirlah yang aktif.
  - `render_is_block_size_invariant`: graf lengkap dengan beberapa node diproses dengan ukuran callback 1, 7, 192, 256, 480, 1024, 2048 → keluaran identik bit.
  - `no_heap_allocation_in_render_block`: setelah blok pemanasan, 1000 panggilan `renderBlock` dengan ukuran acak 1..2048, pesan parameter, dan satu penggantian graf yang sudah di-pending, dengan `operator new` global yang dioverride untuk menghitung → `0` alokasi selama `renderBlock`.
  - `param_messages_sanitized` (Review Focus 1): NaN, inf, `-1e9` lewat `setParam` → keluaran selalu terbatas (tidak ada NaN).
  - `meters_report_peak_and_rms`: sinus amplitudo 0.5 → puncak `0.5` (toleransi `1e-3`), RMS `0.35355` (toleransi `1e-3`); pembacaan kedua mereset puncak.
  - `finished_after_tail`: sumber 1000 frame lewat Delay `timeMs=10, feedback=0.5` → `finished()` bernilai `false` sebelum `1000 + latency + 7680` frame dan `true` sesudahnya.
  - `capture_copies_output`: keluaran yang direkam identik bit dengan keluaran yang dikembalikan.
  - `paused_outputs_silence_and_keeps_position`.
  - `swap_source_while_rendering` (Review Focus 6): sumber diganti 10 kali dari thread kontrol sementara thread lain memanggil `renderBlock`; bersih di bawah `address,undefined` dan `thread`, tanpa kebocoran, dan sumber terakhirlah yang dibaca.
  - `swap_cuts_old_tail_within_crossfade_without_click`: delay dengan ekor panjang diganti graf lain di tengah ekor → energi ekor lama hilang sepenuhnya setelah 960 frame dan selisih antar-sampel `< 0.04`. Tes ini mencatat perilaku yang diketahui; bila nanti ekor dipertahankan, tes ini diubah dengan sengaja.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** `EngineCore` dan `MemorySource`. Pesan parameter berbentuk `struct ParamMsg { int32_t kind; int32_t node; int32_t index; float value; }`. Metrik waktu callback memakai `steady_clock`.
- [ ] **Step 4: Jalankan, pastikan lulus**, juga dengan `-DENGINE_SANITIZE=address,undefined` dan sekali lagi dengan `-DENGINE_SANITIZE=thread`. Sebelum swap graf dianggap selesai, baca kontrak thread attach/detach node di `miniaudio.h` sebagai pembanding rancangan (belum dibaca saat rencana ditulis).
- [ ] **Step 5: Commit dan push** `feat(engine): EngineCore dengan ganti graf tanpa klik, pesan parameter lock-free, meter, dan capture`.

---

### Task 6: Format cache PCM dan sumber file

**Files:**
- Create: `io/pcm_cache.h`, `io/chunked_file_source.{h,cpp}`
- Test: `tests/chunked_file_source_test.cpp`

**Interfaces:**
- Consumes: `AudioSource` (Task 5).
- Produces:
  - Format cache (little-endian): header 32 byte `[magic "FXPC" (4), versi uint32=1, channels uint32 (1 atau 2), sampleRate uint32 (harus 48000), frames uint64, cadangan uint64=0]` diikuti float32 interleaved. `bool writePcmCache(const std::string& path, const float* l, const float* r /*nullptr=mono*/, int64_t frames)` di `pcm_cache.h` (dipakai tes dan JNI).
  - `class ChunkedFileSource : public AudioSource { static std::unique_ptr<ChunkedFileSource> open(const std::string& path, std::string* error); bool waitReady(int timeoutMs); ~ChunkedFileSource(); }`.
- Perilaku: thread pembaca mengisi ring 16 chunk @ 8192 frame. Tiap chunk membawa nomor generasi; `seek` dan `setLoop` menaikkan generasi, dan thread audio membuang chunk generasi lama (mengembalikannya ke antrean bebas). `read` tidak pernah memblokir kecuali setelah `setBlocking(true)` (dipakai render offline). Mono di-upmix ke dua kanal. `seek` dijepit ke `[0, totalFrames]`. `setLoop(start, end)` dengan `start >= end`, nilai negatif, atau `end > totalFrames` ditolak (loop dimatikan); loop berpindah dari `end` ke `start` tanpa celah.

- [ ] **Step 1: Tulis tes yang gagal** (memakai berkas sementara di direktori uji).
  - `reads_file_sequentially_bit_exact`: berkas stereo 100 000 frame acak → hasil `read` (potongan 480) identik dengan data tulisan.
  - `mono_file_is_upmixed`, `empty_file_ends_immediately` dan `file_shorter_than_one_chunk` (Review Focus 3): `eof()` benar dan tidak ada frame berlebih.
  - `rejects_bad_magic_wrong_rate_and_truncated_file`: `open` mengembalikan `nullptr` dengan pesan galat.
  - `seek_discards_stale_chunks`: setelah `seek(50000)`, frame pertama yang dibaca = data pada indeks 50000, tidak ada sisa dari generasi sebelumnya.
  - `seek_clamps_out_of_range` (Review Focus 4): `seek(-5)` → 0, `seek(10^12)` → akhir berkas; tidak crash.
  - `loop_wraps_seamlessly`: loop `[1000, 5000)` selama 20 000 frame → keluaran sama dengan data `[1000,5000)` berulang tanpa celah.
  - `invalid_loop_is_rejected` (Review Focus 4): `setLoop(5, 5)`, `setLoop(10, 3)`, `setLoop(-1, 10)`, `setLoop(0, total+1)` tidak mengubah perilaku (tetap tanpa loop).
  - `blocking_read_delivers_all_frames`: dengan `setBlocking(true)` seluruh berkas terbaca tanpa kekurangan walau thread pembaca lambat (sisipkan `sleep` di pembaca lewat kait uji).
  - `underrun_returns_partial_without_blocking`: dengan pembaca dihentikan, `read` kembali segera dengan jumlah parsial.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** sumber dengan dua `SpscQueue<Chunk*, 32>` (bebas dan penuh) dan satu thread pembaca (`std::thread`, `pread`). Penghentian dan destruktor harus menggabung thread tanpa deadlock.
- [ ] **Step 4: Jalankan, pastikan lulus**, juga di bawah `ENGINE_SANITIZE=thread`.
- [ ] **Step 5: Commit** `feat(engine): format cache PCM dan sumber file berantai dengan seek dan loop`.

---

### Task 7: Renderer offline dan penulis WAV float

**Files:**
- Create: `offline/offline_renderer.{h,cpp}`, `offline/wav_float_sink.{h,cpp}`
- Test: `tests/offline_renderer_test.cpp`

**Interfaces:**
- Consumes: `EngineCore`, `AudioSource`, `GraphDesc`.
- Produces:
  - `class FrameSink { virtual bool write(const float* l, const float* r, int frames) = 0; virtual bool finish() = 0; virtual void abort() = 0; }`.
  - `class WavFloatSink : public FrameSink { explicit WavFloatSink(const std::string& path); }`: WAV PCM float 32-bit, stereo, 48 000 Hz; `finish()` menambal ukuran di header; `abort()` menghapus berkas.
  - `struct RenderOptions { int64_t startFrame = 0; int64_t endFrame = -1; }`, `struct RenderResult { enum class Status { Ok, Cancelled, IoError, BadInput } status; int64_t framesWritten; std::string message; }`.
  - `RenderResult renderOffline(const GraphDesc&, std::unique_ptr<AudioSource>, FrameSink&, const RenderOptions&, std::atomic<bool>* cancel, std::atomic<float>* progress)`.
- Perilaku: memasang `ScopedFlushToZero` di thread render, membuat `EngineCore` sendiri (terpisah dari pratinjau), `setBlocking(true)`, `seek(startFrame)`, lalu memanggil `renderBlock(1024)` sampai `finished()` dengan sumber dibatasi ke `endFrame`. Membuang `graphLatencyFrames()` frame pertama. Jumlah frame yang ditulis selalu `(endFrame - startFrame) + graphTailFrames()`. Pembatalan diperiksa tiap blok; saat batal atau galat I/O, `abort()` dipanggil dan tidak ada berkas tersisa.

- [ ] **Step 1: Tulis tes yang gagal.**
  - `gain_graph_output_equals_scaled_input`: sumber acak 200 000 frame, Gain -6.0206 → hasil WAV yang dibaca ulang `= 0.5 * masukan` (toleransi `1e-4`), panjang tepat `200000 + tailFrames`.
  - `delay_tail_is_flushed_and_length_exact`: Delay `10 ms, fb 0.5` → panjang `= frames + 7680`, dan 256 frame terakhir bernilai di bawah `10^(-4.5)`.
  - `latency_is_removed_from_output`: cabang `Lookahead(240)` dikompensasi; impuls di frame 100 sumber muncul di frame 100 keluaran.
  - `realtime_path_equals_offline` (gerbang paritas): kedua jalur berjalan di thread berbeda, masing-masing dengan `ScopedFlushToZero`, dan sinyal uji memuat ekor yang meluruh sampai daerah denormal (Delay `feedback 0.5` sampai di bawah `1e-38`); `renderBlock` dipanggil dengan ukuran acak 1..2048 untuk graf dan sumber yang sama sampai `finished()` → identik bit dengan keluaran `renderOffline` (setelah buang latensi).
  - `start_and_end_range`: `startFrame=1000, endFrame=5000` → hanya potongan itu yang dirender.
  - `empty_and_tiny_sources` (Review Focus 3): sumber 0 frame, 1 frame, 1023 frame → selesai dengan `Ok` dan panjang yang benar.
  - `cancel_stops_and_removes_file` (Review Focus 5): bendera batal dinyalakan dari thread lain → `Cancelled`, kembali dalam 100 ms setelah dibatalkan, dan berkas keluaran tidak ada.
  - `io_error_returns_status_and_cleans_up` (Review Focus 5): jalur keluaran di direktori yang tidak ada atau tulis ke `/dev/full` → `IoError`, tidak crash, tidak ada berkas setengah jadi.
  - `progress_is_monotonic_and_reaches_1`.
  - `wav_header_is_valid`: penguraian header menghasilkan format 3 (IEEE float), 2 kanal, 48000 Hz, 32 bit, ukuran data cocok.
- [ ] **Step 2: Jalankan, pastikan gagal.**
- [ ] **Step 3: Implementasikan** renderer dan sink. Penulisan memakai buffer interleaved 1024 frame yang dialokasikan sekali.
- [ ] **Step 4: Jalankan, pastikan lulus.**
- [ ] **Step 5: Commit dan push** `feat(engine): renderer offline dan penulis WAV float dengan uji paritas real-time`.

---

### Task 8: Model graf Kotlin (murni JVM)

**Files:**
- Create: `engine/src/main/kotlin/id/voca/engine/{NodeType,GraphSpec,GraphValidator,GraphCodec,PcmCache}.kt`
- Test: `engine/src/test/kotlin/id/voca/engine/{GraphValidatorTest,GraphCodecTest,PcmCacheTest,NodeTypeTest}.kt`

**Interfaces:**
- Produces:
  - `enum class NodeType(val id: Int, val params: List<ParamDef>, val maxInputs: Int)` dengan `SOURCE(0)`, `OUTPUT(1)`, `GAIN(10)`, `PAN(11)`, `MIX(12)`, `DELAY(13)`; `data class ParamDef(val name: String, val default: Float, val min: Float, val max: Float)` dengan nilai yang sama persis seperti tabel parameter di Task 3.
  - `data class NodeSpec(val id: Int, val type: NodeType, val bypass: Boolean = false, val params: FloatArray = type.defaults())`, `data class EdgeSpec(val from: Int, val to: Int, val slot: Int = 0)`, `data class GraphSpec(val nodes: List<NodeSpec>, val edges: List<EdgeSpec>)`.
  - `enum class GraphError { DUPLICATE_ID, UNKNOWN_NODE, NEED_ONE_SOURCE, NEED_ONE_OUTPUT, CYCLE, TOO_MANY_INPUTS, SLOT_IN_USE, BAD_SLOT, BAD_PARAM_COUNT }` dan `object GraphValidator { fun validate(spec: GraphSpec): List<GraphError> }` (aturan sama dengan `validateGraph` C++).
  - `class EncodedGraph(val ints: IntArray, val floats: FloatArray)` dan `object GraphCodec { fun encode(spec: GraphSpec): EncodedGraph }` dengan tata letak Task 3.
  - `object PcmCache { fun write(file: File, left: FloatArray, right: FloatArray? = null) }` dengan format Task 6.

- [ ] **Step 1: Tulis tes yang gagal.** `validator_reports_each_error_kind` (satu graf per `GraphError`), `validator_accepts_fanout_and_parallel_mix`, `codec_layout_is_exact` (graf Source → Gain → Output menghasilkan `ints == [1, 3, 2, 0,0,0,0, 1,10,0,1, 2,1,0,0, 0,1,0, 1,2,0]` dan `floats == [0f]`), `codec_default_params_match_native_table` (nilai default setiap `NodeType` sama dengan Task 3), `pcm_cache_header_bytes` (32 byte pertama sesuai format: magic `FXPC`, versi 1, channel, 48000, frames), `pcm_cache_roundtrip_stereo_and_mono`.
- [ ] **Step 2: Jalankan, pastikan gagal.** `./gradlew --no-daemon :engine:testDebugUnitTest`.
- [ ] **Step 3: Implementasikan** kelas-kelas di atas.
- [ ] **Step 4: Jalankan, pastikan lulus.**
- [ ] **Step 5: Commit** `feat(engine): model graf Kotlin, validator, penyandi untuk JNI, dan penulis cache PCM`.

---

### Task 9: Output Oboe, JNI, dan API Kotlin

**Files:**
- Create: `io/oboe_output.{h,cpp}`, `jni/engine_jni.cpp`, `engine/src/main/kotlin/id/voca/engine/{NativeEngine,AudioEngine,OfflineExport}.kt`
- Modify: `cpp/CMakeLists.txt` (sumber target `engine`)
- Test: `engine/src/androidTest/kotlin/id/voca/engine/EngineDeviceTest.kt` (ditulis di sini, dijalankan di Task 10)

**Interfaces:**
- Consumes: `EngineCore`, `ChunkedFileSource`, `renderOffline`, `GraphCodec`, `GraphSpec`.
- Produces (C++): `class OboeOutput { bool start(EngineCore&, int burstMultiplier, std::string* error); void stop(); StreamInfo info() const; }` dengan `struct StreamInfo { int sampleRate; int framesPerBurst; int bufferFrames; int xruns; double latencyMs; int api; }`. Stream: `LowLatency`, `Exclusive`, `Float`, stereo, `setSampleRate(48000)` dengan konversi sample-rate diizinkan, `Usage::Media`. Callback data memasang `ScopedFlushToZero` sekali per thread callback (stream yang dibuka ulang bisa memakai thread baru, jadi dipasang ulang di callback pertama stream itu) dan tidak memanggil metode kueri stream. Buffer awal 2× burst; thread kontrol (polling tiap 250 ms) menaikkan buffer satu burst sampai maksimum 4× burst bila `xruns` bertambah, dan mencatat `performanceMode` serta `sharingMode` yang benar-benar didapat di `StreamInfo`. Saat stream terputus (`onErrorAfterClose`, mis. headphone dicabut), stream ditutup lalu dibuka ulang di perangkat bawaan (jangan mengasumsikan `deviceId` sama atau kode galat `DISCONNECTED`) dan `EngineCore` tidak di-reset: posisi, graf, dan loop dipertahankan; frame yang hilang selama pembukaan ulang tidak diisi ulang. Pembukaan ulang berjalan di thread terpisah dari callback.
- Produces (JNI, kelas `id.voca.engine.NativeEngine`, semua handle `Long`): `create()`, `destroy(h)`, `loadSource(h, path): Boolean`, `setGraph(h, ints, floats): Int` (kode `GraphError`, `0` = Ok), `setParam(h, node, index, value): Boolean`, `setNodeBypass`, `setGlobalBypass`, `play(h, burstMultiplier): Boolean`, `pause`, `seek`, `setLoop`, `clearLoop`, `meters(h): FloatArray`, `stats(h): FloatArray`, `enableCapture`, `readCapture`, `paramCount(type): Int`, `renderCreate(ints, floats, srcPath, outPath, start, end): Long`, `renderRun(job): Int` (blocking), `renderProgress(job): Float`, `renderCancel(job)`, `renderDestroy(job)`, serta kait uji `debugForceReopen(h)` dan `debugInjectXruns(h, n)` (hanya dipakai `androidTest`). Tanpa panggilan balik dari thread native ke JVM.
- Produces (Kotlin): `class AudioEngine : AutoCloseable` dengan `loadSource(File)`, `setGraph(GraphSpec): List<GraphError>` (validasi Kotlin dulu; hanya graf valid yang dikirim), `setParam(nodeId, index, value)`, `setNodeBypass`, `setGlobalBypass`, `play()`, `pause()`, `seek(frame: Long)`, `setLoop(start, end)`, `clearLoop()`, `meters()`, `stats()`, `close()`. Semua pemanggil kontrol diserialisasi dengan satu kunci Kotlin (SPSC). `close()` idempoten dan aman dipanggil saat stream berjalan. `object OfflineExport { suspend fun render(graph: GraphSpec, source: File, output: File, onProgress: (Float) -> Unit = {}): RenderOutcome }` dengan `sealed interface RenderOutcome { Success(frames), Cancelled, Failed(message) }`; pembatalan coroutine memanggil `renderCancel` dan `renderDestroy` selalu dipanggil.

- [ ] **Step 1: Tulis tes perangkat yang gagal** (belum dijalankan): `EngineDeviceTest` dengan `nativeParamCountMatchesKotlin` (untuk setiap `NodeType` selain SOURCE dan OUTPUT, `NativeEngine.paramCount(type.id) == type.params.size`), `captureMatchesOfflineRender` (lihat Task 10), `noXrunsWithLargeGraphFor10Seconds`, `closeWhilePlayingDoesNotCrash`, `doubleCloseIsSafe`, `streamReopenKeepsPositionAndGraph` (memakai kait uji `NativeEngine.debugForceReopen(h)` yang menutup stream seolah terputus; posisi setelah pembukaan ulang maju dari posisi sebelumnya dan tidak kembali ke nol; graf tetap aktif), `bufferGrowsOnXrunsAndIsBounded` (kait uji `debugInjectXruns` menaikkan buffer dari 2× ke maksimum 4× burst dan tidak melewatinya).
- [ ] **Step 2: Implementasikan** `OboeOutput` dan JNI. Pengecualian C++ tidak boleh lolos ke JNI: setiap fungsi JNI membungkus tubuhnya dan mengembalikan kode galat.
- [ ] **Step 3: Implementasikan** `NativeEngine`, `AudioEngine`, dan `OfflineExport`. `AudioEngine.play()` memanggil `waitReady(500)` pada sumber dan gagal dengan pesan jelas bila belum siap.
- [ ] **Step 4: Verifikasi build.** `./gradlew --no-daemon :engine:assembleDebug :engine:assembleDebugAndroidTest` → `BUILD SUCCESSFUL`, dan `.so` untuk tiga ABI ada di AAR.
- [ ] **Step 5: Jalankan semua tes host dan JVM lagi** (`ctest`, `:engine:testDebugUnitTest`) untuk memastikan tidak ada regresi.
- [ ] **Step 6: Commit dan push** `feat(engine): output Oboe, JNI, dan API Kotlin AudioEngine dan OfflineExport`.

---

### Task 10: Verifikasi di HP, dokumentasi, dan review

**Files:**
- Create: `scripts/check_engine_16kb.sh`
- Modify: `VOCA-Vault/03-Execution/06-Roadmap-V2.md`, `VOCA-Vault/02-Architecture/07-Arsitektur-Mesin-Audio-dan-Graf-V2.md`, `VOCA-Vault/README.md`

**Interfaces:**
- Consumes: seluruh Task 1 sampai 9.
- Produces: `scripts/check_engine_16kb.sh <path .so atau AAR>` yang keluar non-nol bila ada segmen `LOAD` dengan alignment di bawah `0x4000` (memakai `llvm-readelf` dari NDK).

- [ ] **Step 1: Minta izin pengguna** untuk menjalankan tes di Infinix lewat `adb` (instalasi APK tes `id.voca.engine.test`). Aplikasi VOCA dan datanya tidak ikut diinstal ulang atau dihapus.
- [ ] **Step 2: Jalankan tes perangkat.** `./gradlew --no-daemon :engine:connectedDebugAndroidTest`. Yang harus lulus:
  - `captureMatchesOfflineRender` (gerbang paritas di HP): graf Gain + Pan + Delay + Mix, sumber 5 detik 48 kHz. Pemutaran real-time lewat Oboe merekam 2 detik pertama lewat capture, dan hasilnya identik bit dengan `OfflineExport` untuk 2 detik yang sama (sesudah buang latensi, tanpa underrun).
  - `noXrunsWithLargeGraphFor10Seconds`: graf 40 node (campuran Gain, Pan, Delay, Mix) diputar 10 detik di buffer 2× burst → `xruns == 0`, `callbacks > 1500`.
  - `nativeParamCountMatchesKotlin`, `closeWhilePlayingDoesNotCrash`, `doubleCloseIsSafe`, `streamReopenKeepsPositionAndGraph`, `bufferGrowsOnXrunsAndIsBounded`.
  - Uji manual (dicatat apa adanya): cabut dan pasang headphone atau earphone kabel saat playback dan saat render offline berjalan. Playback harus lanjut di perangkat baru tanpa crash; render offline tidak boleh terpengaruh. Bluetooth dicoba hanya bila perangkatnya tersedia, dan bila tidak dicoba dicatat sebagai belum terverifikasi.
  Bila ada yang gagal, perbaiki akar masalah (jangan longgarkan tes) lalu ulangi. Catat model, versi Android, dan hasil sebenarnya.
- [ ] **Step 3: Verifikasi 16 KB dan ukuran.** Tulis `check_engine_16kb.sh`, jalankan pada `.so` tiga ABI hasil `:engine:assembleRelease`, dan catat ukuran tiap ABI.
- [ ] **Step 4: Jalankan seluruh tes terakhir.** `ctest` (dengan `address,undefined` lalu `thread`), `:engine:testDebugUnitTest`, `:app:testDebugUnitTest`, `:dsp:test`. Semua harus hijau; laporkan keluaran sebenarnya.
- [ ] **Step 5: Review independen.** Agent `reviewer` memeriksa diff working tree dari baseline `d630302` khusus modul `:engine` (tanpa membuat commit sementara). Perbaiki temuan penting, lalu ulangi bagian yang terdampak.
- [ ] **Step 6: Perbarui vault.** Roadmap V2: status Tahap 1 beserta bukti (tanggal, perangkat, hasil tes, ukuran). Arsitektur V2: koreksi bagian yang berubah selama implementasi (mis. batas parameter, format cache, antrean pesan). README: tautan ke dokumen ini. Bedakan hasil terukur dari asumsi, dan catat apakah keterbatasan ekor graf (lihat [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]]) terdengar mengganggu saat dicoba, dan tulis batas verifikasi (satu perangkat, belum ada efek kreatif).
- [ ] **Step 7: Commit dan push** `docs(vault): hasil verifikasi Tahap 1 mesin inti` (kode sudah dikomit di task sebelumnya). Pastikan CI hijau.

---

## Tinjauan mandiri

- **Cakupan spek (Tahap 1 di roadmap V2):** executor graf (Task 3 sampai 5), swap graf dengan crossfade (5), smoothing (2, 3), kompensasi latensi (4), file source ring buffer (6), Oboe dan JNI (9), render offline dengan ekor (7), meter (5), API Kotlin load/update graf/param/transport/loop/bypass A/B/render (9), tes null/paritas, tanpa NaN/denormal, swap, JNI di HP (5, 7, 10), `.so` 16 KB dan ukuran AAB (10). Meter per node dan kompensasi level A/B sengaja belum ada (dicatat sebagai batas).
- **Konsistensi tipe:** `AudioSource`, `EngineCore`, `CompiledGraph`, `GraphDesc`, `FrameSink`, dan tata letak penyandian dipakai dengan nama sama di semua task. Tabel parameter ada di Task 3 dan diulang sebagai nilai uji di Task 8 (`codec_default_params_match_native_table`) serta dicocokkan lewat JNI di Task 10 (`nativeParamCountMatchesKotlin`).
- **Gerbang:** "pratinjau dan ekspor identik" dibuktikan oleh `realtime_path_equals_offline` (host) dan `captureMatchesOfflineRender` (HP). "Tanpa klik saat graf berubah" oleh `swap_graph_has_no_click`, `param_change_has_no_click`, dan `global_bypass_crossfades_without_click`.
- **Keputusan yang kuambil sendiri** (bisa dikoreksi): mesin tetap 48 kHz dan resampling dipindah ke pipeline impor; format cache PCM bertajuk 32 byte; tes C++ memakai harness buatan sendiri (tanpa GoogleTest); NDK tidak dibangun di CI; bypass global tidak mengkompensasi level.
