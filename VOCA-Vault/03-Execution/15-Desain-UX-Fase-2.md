---
title: Desain UX Fase 2 — Alur 3 Jalur, Simple/Canvas Mode, Gestur, Playback & Waveform
type: plan
status: accepted
updated: 2026-12-24
tags: [voca, v2, ux, canvas, playback, waveform, nr]
---

# Desain UX Fase 2

Dokumen ini merangkum rancangan UX Fase 2 yang sudah disepakati untuk [[03-Execution/14-Rencana-Induk-V2-Canvas-dan-Rilis|Rencana Induk V2]] (menindaklanjuti **D-089** sampai **D-092** di [[06-Project-Management/02-Decision-Log|Decision Log]]).

## 1. Prinsip Umum

- **Visual-first**: ganti teks keterangan panjang dengan isyarat visual bila lebih jelas (ikon, pin/kunci, arsiran, garis putus-putus, badge kecil). Kartu node tetap berukuran seragam; node seperti Noise Reduction tidak diperbesar hanya karena teks aturan.
- **1 mesin, 3 jalur, tidak ramai tombol**: kontrol sekunder dipindahkan ke menu `⋮`, panel bawah yang bisa dibuka-tutup, atau pill kecil mengambang. Tombol **Ekspor** tetap terlihat langsung dan tidak disembunyikan di menu `⋮`.
- **Satu sumber kebenaran**: Simple Mode, Canvas Mode, Mode Daftar (aksesibilitas), dan Ekspor bekerja di atas satu `ProjectDocument`.

## 2. Referensi Pola Interaksi Android

| Aplikasi | Pola yang diadaptasi |
| --- | --- |
| Alight Motion | Pemilih efek berupa *bottom sheet* (cari + kategori + deskripsi 1 baris), *property panel* ~40% tinggi layar yang bisa diperluas, *dual-mode input* (geser cepat / ketuk angka presisi), dan mode *collapse* kontrol |
| Node Video | Pemisahan gestur (1 jari pan, 2 jari pinch, handle/long-press drag node), *edge auto-pan* saat menyeret ke tepi layar, double-tap background = *Fit All*, double-tap node = fokus, *HUD zoom pill* kecil di pojok |
| Dolby On | **Simple Mode** tenang yang fokus ke waveform besar, toggle Noise Reduction, preset cepat, dan pembanding **A/B** instan |
| BandLab / Koala Sampler | Tombol **Loop** langsung di samping Play, double-tap knob untuk reset ke nilai bawaan, dan getaran haptic singkat |

## 3. Alur Aplikasi & Beranda Terpadu (Opsi 1)

```text
Splash (sistem, singkat, langsung ikut tema aktif)
  └─► Beranda (Home)
       ├─ Header: nama app + Pengaturan (ikon gear)
       ├─ Aksi 3 Jalur:
       │    ├─ Rekam (utama) ──────► Layar Rekam ──(Stop)──► Project: Simple Mode
       │    ├─ Impor Audio/Video ──────────────────────────► Project: mode terakhir (bawaan Simple)
       │    └─ Converter Audio (jalan pintas ekspor cepat) ► Layar Converter 1-2-3
       └─ Daftar Project (judul, durasi, tag status rantai)
            ├─ Kosong: slot maskot stickman + tombol Coba audio contoh (buka Canvas Pendar)
            └─ Tap project ──► buka di mode terakhir project itu
```

- **Converter Audio** diposisikan sebagai jalan pintas ekspor/ubah format cepat (setara alur `Sumber → Hasil` tanpa efek, mendukung banyak file sekaligus).
- **Empty state** memakai slot ilustrasi maskot (diintegrasikan penuh di Fase 3) dan tombol *Coba audio contoh*.

## 4. Simple Mode ↔ Canvas Mode

- Berganti 1 ketuk lewat ikon di Top Bar (label EN: *Simple Mode* / ID: *Mode Ringkas*, menggantikan istilah "Rapikan" agar tidak rancu dengan *Rapikan posisi*).
- **Dari Simple → Canvas**: semua pengaturan NR dan preset langsung terlihat sebagai node nyata di graf.
- **Dari Canvas (graf kustom) → Simple**: graf tidak pernah di-reset dan knob tidak dipaksa tampil di Simple Mode. Area preset menampilkan 1 kartu ringkas *"Susunan Canvas aktif · N node"* + tombol *Edit di Canvas*. Kontrol Play, Loop, A/B, NR, dan Ekspor tetap jalan; memilih preset bawaan lain tetap lewat mode pratinjau (*Terapkan* / *Batal*).

Aturan mode awal:
- Selesai **Rekam** → selalu **Simple Mode**.
- **Impor** baru / *Share → Olah dengan efek* → mengikuti mode terakhir yang dipakai (bawaan pertama kali: **Simple Mode**).
- Buka **project lama** → mode terakhir project tersebut.
- **Audio contoh** → **Canvas Mode** dengan preset Pendar.

## 5. Noise Reduction sebagai Node Nyata di Canvas

- Secara mesin, 5 model ONNX NR berjalan offline dengan cache sebelum graf real-time, dan secara audio model akan menganggap ekor reverb/shimmer sebagai derau jika ditaruh di tengah/akhir.
- Karena itu NR tetap berjumlah maksimal 1 dan selalu tepat setelah `Source` (sesuai aturan `GraphValidator`).
- **Perlakuan UX & visual**:
  - Menambah NR dari mana pun lewat *Tambah Node* otomatis menyelipkannya tepat setelah `Source`.
  - Di canvas, NR menggunakan **ukuran kartu standar** dengan **ikon pin/kunci kecil** di sudut (isyarat visual posisi tetap di belakang Sumber, tanpa teks panjang yang memperbesar kartu).
  - Tap node NR membuka panel berisi pilihan model, kekuatan (attenuation), campuran (wet/dry), bypass, dan hapus — sinkron 2 arah dengan toggle NR di Simple Mode.

## 6. Editor Canvas, Gestur, & Panel Efek

- **Top Bar 1 baris berbasis ikon**: `Back`, `Judul`, `Undo`, `Redo`, `Switch Mode`, **`Ekspor` (selalu terlihat)**, `⋮` (Preset tersimpan, Mode Daftar, Rapikan posisi).
- **Bar player + mini waveform bawah collapsible**: tombol ciutkan mengubahnya menjadi floating `Play` (dengan ring progres tipis dan tombol buka lagi) berdampingan dengan floating `+` Tambah Node.
- **HUD Zoom Pill** kecil semi-transparan di kiri bawah (`−`, `Fit`, `+`), menggantikan baris penuh 48 dp.
- **Drag node dual-mode**:
  - Handle kanan: drag instan (0 ms) saat `scale >= 0.55f`, radius sentuh dihitung dalam **screen dp** (`24 dp`), bukan world unit.
  - Badan node: **long-press ~220 ms** di semua level zoom (hitbox minimum `48×48 dp` screen-space) dengan haptic singkat dan lift visual. Geser langsung di badan node tetap melakukan pan canvas supaya tidak salah seret.
- **Edge auto-pan kamera**: aktif saat drag node maupun drag kabel masuk zona tepi (`~52 dp`), jeda singkat `~120 ms`, kurva kecepatan kuadratik (`~90` sampai `~420 dp/dtk` screen-space) + indikator visual tipis di tepi layar.
- **Double-tap**: di area kosong → *Fit All*; di kartu node → fokus ke node itu.
- **AddNodeSheet (Bottom Sheet)**: pencarian nama/fungsi, chip kategori horizontal, opsi pasang menempel di atas (*Sisipkan / Cabang paralel / Taruh bebas*), deskripsi 1 baris, badge *Berat* dan kuota node.
- **EffectPanel ringkas**: tinggi awal ~40% layar agar node terpilih tetap terlihat, bisa diperluas saat membuka *Detail*. Parameter terlokalisasi lengkap dengan satuan (`%`, `dtk`, `Hz`, `dB`) dan label pilihan jelas (bukan `0/1/2`), double-tap knob untuk reset, dan tanpa `runCatching` di composition.
- **GraphList (aksesibilitas)**: lebih ringkas, mengganti tombol besar berulang dengan aksi ikon/menu yang rapi.

## 7. Playback & Waveform

- **Auto-rewind**: menekan Play saat posisi berada di ujung audio atau di tengah ekor efek otomatis memutar ulang dari `0:00` tanpa perlu menggeser waveform.
- **Loop (`↻`)**: tombol tepat di samping Play yang mengaktifkan `EngineCore::setLoop(0, totalFrames)` agar pemutaran mengulang mulus sementara ekor efek putaran sebelumnya tetap mengalir.
- **Status ekor efek**: penanda visual/teks singkat saat audio asli selesai dan tinggal ekor reverb/delay yang berjalan.
- **Processed waveform + zona ekor**: dihitung asinkron (debounced) untuk audio berdurasi ≤ 3 menit agar waveform mencerminkan perubahan efek (dan membedakan zona ekor lewat garis batas & warna lebih lembut). Audio > 3 menit fallback aman ke waveform sumber/NR.
- **Perilaku A/B di zona ekor**: crossfade tetap halus di dalam `0..T`; saat playhead melewati `T` dan pengguna pindah ke **Asli (A)**, pemutaran berhenti bersih dan klik Play berikutnya mulai dari `0:00`.
- **Zoom waveform (Simple Mode)**: resolusi puncak lebih rapat dengan pinch-to-zoom horizontal (`1×–8×`) dan geser horizontal, serta tombol cepat kembali ke `1×`.

## 8. Pembagian Eksekusi

| Sub-tahap | Cakupan |
| --- | --- |
| **2A** | Dokumentasi ini, upgrade Playback (`Loop`, auto-rewind, `inTail`, A/B di ekor), helper processed waveform + ekor, dan set ikon vektor baru (termasuk ikon gear `ic_settings`) |
| **2B** | Migrasi NR sebagai node nyata di `ProjectDocument`/graf, Beranda Terpadu, Simple Mode ↔ Canvas Mode, dan Converter bertahap 1-2-3 |
| **2C** | Layout Canvas baru (Top Bar ikon, collapsible player + floating Play/`+`, HUD zoom pill, dual-mode drag node, edge auto-pan, double-tap, visual kartu NR) |
| **2D** | `AddNodeSheet`, `EffectPanel` (lokalisasi/satuan/enum/expandable), `GraphList` ringan, dan verifikasi visual menyeluruh di emulator |
