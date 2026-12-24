---
title: Validasi D-084 dan Optimasi DSP Pensl V2
updated: 2026-12-25
tags:
  - pensl
  - audio
  - pengujian
  - d-084
---

# Validasi D-084 dan Optimasi DSP Pensl V2

Tindak lanjut [[04-Quality/02-Validasi-Pensl-24-Des]], [[04-Quality/03-Fase-1-Buffer-dan-Pitch-Pensl]], dan D-084 di [[06-Project-Management/02-Decision-Log]].

Basis perubahan di commit `5dc2f02` (`perf(engine): aktifkan ADPF Oboe dan optimasi jalur DSP Shimmer`). Perangkat uji fisik Infinix X6871 (Android 16, SoC MT6896), terhubung daya, paket preview terisolasi `app.project.kel2.v2test`, sampel bawaan `after_rain.flac` dalam loop, `foreground=true`, gain pengujian −60 dB setelah seluruh efek.

## Perubahan di `5dc2f02`

1. Mengaktifkan `s->setPerformanceHintEnabled(true)` (ADPF) pada `engine/src/main/cpp/io/oboe_output.cpp`.
2. Optimasi DSP *bit-exact* tanpa mengubah karakter suara:
   - Menambahkan `GranularPitch::processMono` agar `ShimmerNode::runDual` tidak menjalankan interpolasi kubik dua kanal identik untuk masukan mono.
   - Fast-path pointer kontigu dan penggabungan enam pembagian menjadi satu perkalian `1/120` di `FracDelay::readSixPoint`.
   - Cache offset integer pantulan awal/akhir di `ShimmerReverb` saat `scale_` tidak berubah.
   - Cache kompensasi `1 / sqrt(drive)` di `SaturationNode` saat `drive` tidak berubah.
3. Dua tes host C++ baru di `engine/src/main/cpp/tests/creative_dsp_test.cpp`: `granular_pitch_process_mono_matches_stereo_bit_for_bit` dan `frac_delay_six_point_matches_reference_polynomial_across_wrap`.

### Verifikasi host dan JVM

- C++ `engine_tests` `Release`: **310/310 lulus** (0 gagal).
- C++ `engine_tests` `ASan+UBSan` (`ASAN_OPTIONS=detect_leaks=0`): **lulus seluruhnya**.
- C++ `engine_tests` `TSan`: **lulus seluruhnya** (462,64 detik).
- JVM (`:dsp:test`, `:engine:testDebugUnitTest`, `:app:testDebugUnitTest`): **476/476 lulus** (77 berkas XML, 0 gagal, 0 error).

## Diagnostik `CallbackProbe` (Infinix X6871, `burst=2`)

Pengukuran memakai build `-PisolatedTest -PprofileCallbacks` (`maxDropped=0` di semua putaran). Log sistem mengonfirmasi ADPF aktif di MT6896 (`mtkpower@impl: [close] ADPF: tgid=31616, sid=1`).

| Kondisi | `share` (<70%) | `cpuPct` | `avgUs/cb` (wall / cpu) | `peak wallUs` (med / p95 / p99 / max) | `peak cpuUs` (med / p95 / p99 / max) | ctxsw (`vol` / `invol`) | `periodUs` max pasca-1 dtk | `idleUs` max pasca-1 dtk | Xrun | Suhu °C |
|---|---:|---:|---|---:|---:|---|---:|---:|---:|---|
| `pendar` 180 dtk — ADPF OFF | 66,32% | 66,45% | 3.576,3 / 3.400,6 | 4.207,7 / 5.512,0 / 5.852,5 / 6.142,1 | 3.765,4 / 5.181,8 / 5.226,2 / 5.252,0 | 0 / 160 | 31.239,0 µs | 27.676,6 µs | 0/0 | 34,8 → 34,5 |
| `pendar` 180 dtk — ADPF ON (pra-opt) | 63,71% | 66,92% | 3.435,6 / 3.270,1 | 4.165,5 / 4.577,0 / 5.493,0 / 25.572,9 | 3.771,6 / 4.042,8 / 5.171,5 / 5.254,3 | 0 / 123 | 25.679,9 µs | 6.883,2 µs | 0/2 | 34,4 → 34,4 |
| `pendar` 180 dtk — ADPF ON + opt (`5dc2f02`) | **61,55%** | 64,94% | 3.321,7 / 3.164,4 | 3.899,7 / 4.289,8 / 4.897,5 / 7.961,3 | 3.530,8 / 3.700,1 / 4.358,2 / 4.876,3 | 1 / 139 | 8.261,0 µs | 6.141,9 µs | 0/0 | 33,5 → 33,5 |
| `asli` 90 dtk — ADPF OFF | 0,82% | 4,16% | 76,7 / 63,3 | 142,4 / 350,5 / 566,7 / 772,9 | 110,2 / 135,4 / 212,5 / 757,5 | 1 / 15 | 8.383,1 µs | 8.362,8 µs | 0/0 | 34,5 |
| `asli` 90 dtk — ADPF ON + opt (`5dc2f02`) | **0,69%** | 6,61% | 64,2 / 52,1 | 174,5 / 369,5 / 469,2 / 798,2 | 80,0 / 127,7 / 201,8 / 580,5 | 0 / 19 | 8.216,2 µs | 8.194,4 µs | 0/0 | 33,5 → 33,6 |

### Bukti akar masalah xrun

Pada jendela xrun `pendar` ADPF ON pra-opt (`02:56:33`), satu callback mencatat:

- `wallUs = 25.572,9 µs` (25,57 ms)
- `cpuUs = 2.952,3 µs` (2,95 ms — beban DSP normal)
- `voluntary = 0`, `involuntary = 1`
- `underrunFrames = 512/512` (tidak ada underrun pembaca berkas)

Artinya xrun muncul akibat **preemption paksa oleh scheduler OS (~22,6 ms)** saat thread audio berada di dalam `onAudioReady`, bukan karena lonjakan DSP, penguncian mutex, atau pembaca sumber. ADPF bersama optimasi DSP menekan `peak cpuUs p95` sebesar −28,6% (5.181,8 → 3.700,1 µs), `peak wallUs p95` sebesar −22,2% (5.512,0 → 4.289,8 µs), dan `idleUs` maksimum pasca-1 detik sebesar −77,8% (27,68 → 6,14 ms), tetapi tidak dapat menghilangkan preemption OS sesaat dari perangkat.

## Uji D-084 `pendar` 600 detik (tanpa `-PprofileCallbacks`)

Build bersih pasca-`:engine:externalNativeBuildCleanDebug` di commit `5dc2f02` (`PenslTiming count = 0`, `burst` 256 frame pada 48 kHz).

| Konfigurasi | `share` (<70%) | `cpuPct` | Buffer awal → akhir | Latensi ms | Xrun | Underrun | Suhu °C | Catatan gangguan |
|---|---:|---:|---|---:|---:|---:|---|---|
| `pendar`, `burst=2` (10,67 ms) | **59,78%** | 62,35% | 512 → 768 | 22,39 (akhir) | 0/1 | 512/512 | *(baseline tergulung)* → 33,9 | 1× stall `10,99 ms` di detik 166; `adaptBuffer` menaikkan ke 768 frame, lalu 0 xrun selama 434 detik sisa. |
| `pendar`, `burst=3` (16,00 ms) | **37,71%** | 40,27% | 768 → 1.024 | 27,39 / 24,59 / 32,18 | 0/2 | 768/768 | 33,9 → 36,1 | 0 xrun selama 525 detik, lalu 1× preemption OS `32,41 ms` di detik 526; `adaptBuffer` menaikkan ke 1.024 frame. |

## Keputusan dan batasan

1. **`burstMultiplier` tetap `2` (adaptif hingga `4`)** di `engine/src/main/kotlin/id/voca/engine/AudioEngine.kt`. Preemption OS 25–32 ms melampaui bahkan 4 burst (21,33 ms), jadi menaikkan buffer awal ke 3 burst hanya menambah latensi dasar tanpa menjamin nol xrun.
2. **Tahap 1 ditutup sesuai pilihan opsi 2 (25 Desember 2026)**: beban CPU `pendar` kini konsisten jauh di bawah batas 70% D-084 (59,78% di `burst=2`, 37,71% di `burst=3`) tanpa underrun sumber, dengan catatan terbuka bahwa preemption OS sesaat pada Infinix X6871 (XOS / MT6896) masih dapat memicu 1–2 xrun langka dalam 10 menit sebelum `adaptBuffer()` memulihkan stream.
3. **Batas verifikasi**: pengujian hanya berjalan pada satu perangkat fisik yang terhubung daya. Enam preset lain (`ruang`, `lofi`, `podcast`, `voiceover`, `natural`, `asli`) belum diulang 600 detik pasca-`5dc2f02`; perangkat lebih lemah, mode hemat baterai, dan interaksi geser kenop panjang belum teruji.
