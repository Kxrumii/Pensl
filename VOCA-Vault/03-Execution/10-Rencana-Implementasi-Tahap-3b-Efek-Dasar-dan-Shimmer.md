# Rencana Implementasi Tahap 3b: Efek Dasar dan Shimmer

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Melengkapi efek dasar yang lazim dan membuat alur bergaya Purpl bisa disusun dari node biasa dengan suara yang lebih dekat.

**Architecture:** Parameter baru selalu ditambahkan di akhir tabel node sehingga nilai bawaan node lama tidak bergeser. Efek baru berupa node terpisah dengan pola Tahap 3. Umpan balik tetap hanya ada di dalam node, jadi graf tetap tanpa siklus.

**Tech Stack:** C++17 (`:engine`), Kotlin (`NodeType`), CMake, tes host buatan sendiri, Python (`scripts/dengar.py`).

**Spec:** [[01-Product/06-Spesifikasi-V2-Pengolah-Efek-Audio]] dan temuan di [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]].

## Temuan yang mendasari

Diukur 23 Desember 2026 dari klip demo resmi Purpl (AAC 128 kbps): separuh suara asli dan separuh hasil olahan disejajarkan, lalu frasa asli yang sama dilewatkan ke chorus + shimmer kita dengan susunan paralel. Setelan Purpl dibaca dari video; sebagian berupa kata (misalnya ukuran ruang), jadi pemetaannya perkiraan.

| Ukuran | Purpl | Mesin kita |
|---|---|---|
| Level sinyal efek terhadap suara asli | +0,6 sampai +1,7 dB | -8 sampai -10 dB |
| Porsi energi 4 sampai 20 kHz di ekor (vokal, shimmer naik) | -5,8 dB | -25,7 dB |
| Laju luruh ekor vokal (setara RT60) | 8,9 s | 7,8 s |
| Lebar stereo (korelasi kiri-kanan efek) | 0,02 | -0,03 |

Panjang ekor dan lebar stereo sudah sebanding. Yang jauh berbeda adalah level dan kecerahan.

## Global Constraints

- ABI `arm64-v8a` dan `x86_64`; `.so` sejajar `0x4000`; `-O3 -ffp-contract=off`, tanpa `-ffast-math`.
- `process` tanpa alokasi; hasil identik untuk ukuran blok 1 sampai `kMaxBlock`; `reset` deterministik.
- Id node tidak pernah berubah. Id baru: PHASER 29, FLANGER 30, VIBRATO 31, EQ5 32, WIDTH 33, BITCRUSHER 34.
- Parameter baru hanya di akhir tabel. Tabel C++ dan `NodeType.kt` harus sama persis.
- Nama node, parameter, dan preset buatan sendiri. Nama kontrol Purpl tidak dipakai.
- Tanpa dependency baru.
- Tiap task: tes dulu, lihat gagal, implementasi, tes host polos hijau, commit. ASan+UBSan dan TSan dijalankan di task terakhir dan sesudah task 5.
- Node baru masuk ke `node_contract_test.cpp`, `ENGINE_CORE_SOURCES`, `node_registry.cpp`, `builtin_nodes.h`, `node_types.h`, `NodeType.kt`, dan `NodeTypeTest.kt`.

Perintah tes host (dipakai semua task):

```bash
cmake --build build/engine-plain -j8 && ./build/engine-plain/engine_tests | tail -1
```

Expected: `N tes, 0 gagal`. Perintah tes Kotlin: `./gradlew --no-daemon :engine:testDebugUnitTest`, expected `BUILD SUCCESSFUL`.

## Review Focus

1. `feed` dan `amount` penuh dengan decay maksimum dan dua arah: ekor harus meluruh, bukan menumpuk (Task 5).
2. Level wet dinaikkan sementara resonansi FDN sudah tinggi di size 0 decay 12: puncak keluaran harus tetap terbatas (Task 1).
3. Interval, jumlah suara chorus, atau jenis distorsi diubah saat diputar: tanpa bunyi klik (Task 3, 6, 11).
4. Rekaman dengan desis latar: gate shimmer tidak boleh terbuka karena desis (Task 4).
5. Susunan bergaya Purpl dengan harmoni dan shimmer sekaligus: beban HP bisa melewati 50% anggaran (Task 14).

---

### Task 0: Menurunkan beban graf kreatif

Perbaikan review Tahap 3 menambah beban graf kreatif di HP sekitar 6% (2,73 ke 2,91 ms, gate 2,67 ms). Pengukuran per node satu kali jalan menunjuk doubler (+53 µs) dan reverb (+67 µs), yang sama-sama memakai `XfadeDelay`.

**Files:** Modify `graph/nodes/doubler.cpp`, `reverb.cpp`, `delay.cpp`, `dsp/xfade_delay.h`, `dsp/wet_band.h`; Test `tests/creative_stability_test.cpp`.

- [ ] Rekam vektor keluaran ketiga node (termasuk saat waktu tunda diubah) dan tes `delay_nodes_output_is_unchanged`: selisih maksimum ≤ 1e-6.
- [ ] Jalur cepat saat tidak ada crossfade dan tidak ada ramp: keputusan diambil sekali per blok, bukan per sampel. Hasil tetap identik di ukuran blok 1 sampai `kMaxBlock`.
- [ ] Tes host hijau.
- [ ] **Minta izin**, lalu ukur di HP bergantian dengan kode sebelumnya (empat kali tiap versi). Target rata-rata graf kreatif di bawah 2,67 ms. Bila tidak tercapai, catat angkanya dan minta keputusan soal gate.
- [ ] Commit `perf(engine): beban node bertunda lebih ringan`.

### Task 1: Level wet reverb dan shimmer

**Files:** Modify `engine/src/main/cpp/graph/nodes/reverb.cpp`, `shimmer.cpp`; Create `dsp/soft_limit.h`; Test `tests/creative_stability_test.cpp`.

**Interfaces:** Produces `inline float softLimit(float x)` (nyaris lurus di bawah 0,5, tidak pernah melewati 2,0).

- [ ] Tes `reverb_wet_level_matches_input`: noise amp 0,25 selama 4 s, `REVERB` size 0,6 decay 2,5 mix 1; RMS detik 2 sampai 4 berada dalam ±3 dB dari RMS masukan. Sama untuk `SHIMMER` mix 1 amount 0,4.
- [ ] Tes `reverb_wet_stays_bounded_at_resonance`: sinus amp 1,0 pada 100 sampai 4000 Hz (langkah 100 Hz), size 0, decay 12, mix 1; puncak keluaran ≤ 2,0.
- [ ] Jalankan, expected gagal pada tes level.
- [ ] Naikkan gain wet **sesudah** titik ambil umpan balik (supaya stabilitas shimmer tidak berubah), lalu `softLimit` pada wet.
- [ ] Tes host hijau, termasuk tes stabilitas shimmer lama. Commit `fix(engine): level wet reverb dan shimmer sebanding dengan sinyal asli`.

### Task 2: Kecerahan ekor dan rentang frekuensi shimmer

**Files:** Modify `shimmer.cpp`, `dsp/fdn_reverb.{h,cpp}` bila perlu, `NodeType.kt`; Test `tests/creative_nodes_test.cpp`.

**Interfaces:** `SHIMMER` bertambah `lowCutHz` [20, 2000] bawaan 20 (index 8) dan `highCutHz` [500, 20000] bawaan 20000 (index 9), dipasang pada wet lewat `WetBand`.

- [ ] Tes `shimmer_low_damping_gives_bright_tail`: gergaji 220 Hz selama 2 s lalu senyap; amount 0,5, damping 0, mix 1. Porsi energi 4 sampai 16 kHz pada ekor minimal -14 dB terhadap total.
- [ ] Tes `shimmer_high_cut_darkens_wet`: `highCutHz=2000` menurunkan porsi 4 sampai 16 kHz minimal 12 dB.
- [ ] Jalankan, expected gagal.
- [ ] Low-pass di loop mengikuti damping: 18000 Hz pada damping 0 sampai 4000 Hz pada damping 1.
- [ ] Tes host hijau. Commit `feat(engine): ekor shimmer bisa terang dan dibatasi rentangnya`.

### Task 3: Interval shimmer

**Files:** Modify `shimmer.cpp`, `NodeType.kt`; Test `creative_nodes_test.cpp`.

**Interfaces:** `SHIMMER` index 10 `interval` [0, 2] bawaan 2: 0 = 5 semitone, 1 = 7, 2 = 12. Arah turun memakai kebalikannya.

- [ ] Tes `shimmer_interval_shifts_tail`: sinus 220 Hz; dengan `interval=1` amplitudo ekor di 329,6 Hz lebih dari 3 kali amplitudo di frekuensi yang sama pada `interval=2`.
- [ ] Tes `shimmer_interval_change_has_no_click`: ganti 2 ke 0 di tengah sinus; selisih antarsampel maksimum tidak lebih dari 1,5 kali keadaan tanpa pergantian.
- [ ] Tes `shimmer_both_directions_decays` diperluas ke tiga interval dan seluruh size.
- [ ] Jalankan, expected gagal; implementasi (rasio `2^(semitone/12)`); hijau. Commit `feat(engine): pilihan interval shimmer`.

### Task 4: Shimmer hanya pada nada yang ditahan

**Files:** Create `dsp/sustain_detector.h`; Modify `shimmer.cpp`, `NodeType.kt`; Test `tests/creative_dsp_test.cpp`, `creative_nodes_test.cpp`.

**Interfaces:** Produces `class SustainDetector { void reset(); float tick(float l, float r); }` yang mengembalikan 0 sampai 1. `SHIMMER` index 11 `holdOnly` [0, 1] bawaan 0 (0 = selalu aktif). Gate dipasang pada kiriman ke pitch shifter.

Aturan detektor: terbuka bila level di atas -45 dBFS selama minimal 300 ms tanpa onset baru (kenaikan envelope cepat lebih dari 6 dB di atas envelope lambat). Naik dengan konstanta waktu 400 ms, turun 200 ms.

- [ ] Tes `sustain_opens_on_held_note` (sinus 1,5 s, nilai akhir > 0,8), `sustain_stays_closed_on_short_notes` (ketukan 100 ms tiap 250 ms, maksimum < 0,2), `sustain_ignores_noise_floor` (noise -55 dBFS 3 s, maksimum < 0,05).
- [ ] Tes `shimmer_hold_only_mutes_short_notes`: pada `holdOnly=1`, amplitudo oktaf dari ketukan pendek kurang dari 25% dibanding `holdOnly=0`, sedangkan nada 3 s minimal 70%.
- [ ] Jalankan, expected gagal; implementasi; hijau. Commit `feat(engine): shimmer bisa muncul hanya pada nada yang ditahan`.

### Task 5: Umpan balik termodulasi (feed)

**Files:** Modify `shimmer.cpp`, `reverb.cpp`, `NodeType.kt`; Create `dsp/feed_loop.h`; Test `creative_stability_test.cpp`.

**Interfaces:** Produces `class FeedLoop { void prepare(); void reset(); void tick(float& l, float& r); }` (chorus pendek di jalur balik). `REVERB` index 9 dan `SHIMMER` index 12: `feed` [0, 1] bawaan 0.

- [ ] Tes `feed_zero_is_bit_identical`: keluaran `feed=0` sama persis dengan vektor yang direkam sebelum perubahan.
- [ ] Tes `feed_full_still_decays`: semua size (0 sampai 1 langkah 0,1), decay 12, amount 1, feed 1, direction 0 sampai 2; puncak detik 18 sampai 20 lebih kecil dari detik 4 sampai 6.
- [ ] Tes `feed_thickens_tail`: `feed=1` mengubah ekor (selisih RMS terhadap `feed=0` lebih dari -20 dB).
- [ ] Jalankan, expected gagal; implementasi; hijau di polos, ASan+UBSan, TSan. Commit `feat(engine): umpan balik termodulasi di reverb dan shimmer`.

### Task 6: Chorus sampai lima suara dan rentang frekuensi

**Files:** Modify `chorus.cpp`, `NodeType.kt`; Test `creative_nodes_test.cpp`.

**Interfaces:** `CHORUS` index 4 `voices` [2, 5] bawaan 2; index 5 `lowCutHz` [20, 2000] bawaan 20; index 6 `highCutHz` [500, 20000] bawaan 20000.

- [ ] Tes `chorus_default_is_unchanged`: nilai bawaan menghasilkan keluaran yang sama persis dengan vektor sebelum perubahan.
- [ ] Tes `chorus_five_voices_keep_level` (RMS wet voices=5 dalam ±2 dB dari voices=2), `chorus_low_cut_removes_bass` (sinus 80 Hz pada `lowCutHz=800` mix 1 turun minimal 18 dB), `chorus_voice_change_has_no_click`.
- [ ] Jalankan, expected gagal; implementasi (bobot suara diramp, fase disebar rata); hijau. Commit `feat(engine): chorus sampai lima suara dengan rentang frekuensi`.

### Task 7: Flanger dan phaser

**Files:** Create `graph/nodes/flanger.cpp`, `phaser.cpp`; Modify daftar node baru di Global Constraints; Test `creative_nodes_test.cpp`.

**Interfaces:**
- `FLANGER`: rateHz [0,05, 8] 0,25; depthMs [0, 8] 2; delayMs [0,2, 10] 1; feedback [-0,9, 0,9] 0,5; mix [0, 1] 0,5; stereoPhase [0, 1] 0,5.
- `PHASER`: rateHz [0,05, 8] 0,5; depth [0, 1] 0,7; feedback [0, 0,9] 0,4; stages [2, 12] 6 (dibulatkan genap); mix [0, 1] 0,5; stereoPhase [0, 1] 0,5.

- [ ] Tes `flanger_static_comb`: depth 0, delay 1 ms, feedback 0, mix 0,5: sinus 500 Hz turun minimal 20 dB, sinus 1000 Hz dalam ±0,5 dB.
- [ ] Tes `phaser_makes_notches`: depth 0, mix 0,5: di antara sinus 100 sampai 8000 Hz ada gain < -12 dB dan ada gain > -1 dB.
- [ ] Tes `phaser_and_flanger_mix_zero_is_dry`.
- [ ] Jalankan, expected gagal; implementasi; tes host dan Kotlin hijau. Commit `feat(engine): node flanger dan phaser`.

### Task 8: Vibrato

**Files:** Create `graph/nodes/vibrato.cpp`; Modify daftar node baru; Test `creative_nodes_test.cpp`.

**Interfaces:** `VIBRATO`: rateHz [0,1, 12] 5; depthCents [0, 100] 20. Baris tunda termodulasi; amplitudo tunda `(2^(cents/1200) - 1) * 48000 / (2π * rate)` sampel, dibatasi 20 ms.

- [ ] Tes `vibrato_depth_matches_cents`: sinus 440 Hz, rate 5, depth 50: frekuensi dari jarak zero crossing berayun 50 ± 8 cent.
- [ ] Tes `vibrato_slow_and_deep_stays_in_bounds`: rate 0,1, depth 100, noise 3 s: semua sampel finite dan |x| ≤ 1.
- [ ] Jalankan, expected gagal; implementasi; hijau. Commit `feat(engine): node vibrato`.

### Task 9: Lebar stereo

**Files:** Create `graph/nodes/width.cpp`; Modify daftar node baru; Test `tests/nodes_test.cpp`.

**Interfaces:** `WIDTH`: width [0, 2] 1; bassMonoHz [20, 500] 20 (mati).

- [ ] Tes `width_zero_is_mono` (L == R), `width_one_is_identity` (selisih < 1e-6), `width_bass_mono_keeps_highs` (sinus berlawanan fase: 60 Hz turun minimal 10 dB pada bassMonoHz 200, 2 kHz turun kurang dari 1 dB).
- [ ] Jalankan, expected gagal; implementasi mid/side; hijau. Commit `feat(engine): node lebar stereo`.

### Task 10: Bitcrusher

**Files:** Create `graph/nodes/bitcrusher.cpp`; Modify daftar node baru; Test `nodes_test.cpp`.

**Interfaces:** `BITCRUSHER`: bits [2, 16] 8; rateHz [500, 48000] 12000; mix [0, 1] 1.

- [ ] Tes `bitcrusher_bits_limits_levels` (bits 4: nilai unik keluaran ≤ 17), `bitcrusher_rate_holds_samples` (rate 6000: nilai berganti tiap 8 sampel), `bitcrusher_mix_zero_is_dry`.
- [ ] Jalankan, expected gagal; implementasi dengan akumulator fase (tidak bergantung ukuran blok); hijau. Commit `feat(engine): node bitcrusher`.

### Task 11: Jenis distorsi

**Files:** Modify `saturation.cpp`, `dsp/shaper.h`, `NodeType.kt`; Test `creative_nodes_test.cpp`.

**Interfaces:** `SATURATION` index 4 `type` [0, 2] 0: 0 = lembut (sekarang), 1 = overdrive asimetris, 2 = fuzz.

- [ ] Tes `saturation_type_zero_is_unchanged` (sama persis dengan vektor lama), `saturation_overdrive_adds_even_harmonics` (sinus 440: harmonik ke-2 > -30 dB pada type 1, < -60 dB pada type 0), `saturation_fuzz_is_bounded` (|x| ≤ 1,5 pada drive 36), `saturation_type_change_has_no_click`.
- [ ] Jalankan, expected gagal; implementasi (perpindahan jenis diramp; DC dari bentuk asimetris dibuang dengan high-pass 10 Hz); hijau. Commit `feat(engine): overdrive dan fuzz di node saturasi`.

### Task 12: EQ lima band

`EQ3` sudah parametrik (dua shelf dan satu peak). Yang ditambahkan di sini adalah versi lima band.

**Files:** Create `graph/nodes/eq5.cpp`; Modify daftar node baru; Test `nodes_test.cpp`.

**Interfaces:** `EQ5`: lowFreq, lowGainDb; peak1Freq, peak1GainDb, peak1Q; peak2Freq, peak2GainDb, peak2Q; peak3Freq, peak3GainDb, peak3Q; highFreq, highGainDb. Bawaan 100, 0; 300, 0, 1; 1000, 0, 1; 3500, 0, 1; 8000, 0. Gain [-18, 18], Q [0,2, 8], frekuensi [20, 20000].

- [ ] Tes `eq5_flat_is_identity` (selisih < 1e-5), `eq5_each_peak_boosts_its_frequency` (+12 dB ± 0,5 di tiap frekuensi peak), `eq5_shelves_boost_ends`.
- [ ] Jalankan, expected gagal; implementasi memakai `dsp/biquad.h` dengan pola `eq3.cpp`; hijau. Commit `feat(engine): node EQ lima band`.

### Task 13: Alat render untuk graf bercabang

**Files:** Modify `tools/render_chain.{h,cpp}`, `tools/engine_render.cpp`; Test `tests/render_chain_test.cpp`.

**Interfaces:** `engine_render <in.fxpc> <out.wav> --graph <file>`. Isi file: baris `node <id> <nama>[:p=v,...]` dan `edge <dari> <ke> [slot]`; id 0 adalah sumber, `output` wajib ada.

- [ ] Tes `graph_file_parallel_equals_manual_mix`: graf sumber ke mix (slot 0) dan sumber ke gain -6 dB ke mix (slot 1) menghasilkan keluaran 1,501 kali masukan (±0,001).
- [ ] Tes `graph_file_cycle_is_rejected` dan `graph_file_unknown_node_is_rejected`.
- [ ] Jalankan, expected gagal; implementasi; hijau. Commit `feat(engine): alat render host membaca graf bercabang`.

### Task 14: Susunan bergaya Purpl, ukur, dan dengar

**Files:** Create `scripts/graf/kilau-senja.txt`; Modify `scripts/dengar.py`, `engine/src/androidTest/kotlin/id/voca/engine/EngineDeviceTest.kt`, vault (`02-Architecture/07-...`, `03-Execution/06-Roadmap-V2.md`, Decision Log).

Susunan: sumber ke chorus (voices 4) lalu shimmer (holdOnly 1, feed 0,5) ke mix, ditambah jalur kering langsung ke mix, lalu saturasi opsional di cabang wet. Nama "Kilau Senja" sementara.

- [ ] Tambahkan susunan ke `dengar.py` sebagai `10-susunan` dengan shimmer naik, turun, dan dua arah.
- [ ] Ulangi pengukuran terhadap klip Purpl (berkas di luar repo); catat angka apa adanya di vault.
- [ ] Tes perangkat `creativeGraphRunsWithoutXruns` memakai susunan ini. Catat beban; bila di atas 50% anggaran, laporkan dan jangan ubah batasnya tanpa persetujuan. **Minta izin sebelum memasang APK.**
- [ ] Tes host polos, ASan+UBSan, TSan; tes JVM; `:app:lintDebug`; `:engine:assembleRelease`; cek alignment 16 KB.
- [ ] User mendengarkan file di IEM. Commit dokumen dan push.
- [ ] Review independen seluruh Tahap 3b.
