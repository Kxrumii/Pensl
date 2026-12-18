---
title: "Skema database Room dan manajemen storage — VOCA"
type: architecture
status: needs-review
updated: 2026-12-18
tags: [voca, database, room, storage, privacy]
---

# Skema database Room dan manajemen storage

Kembali ke [[README|Beranda VOCA]].

Bagian 1 dan 2 menggambarkan skema yang ada di kode (Room versi 1, `app/schemas/`). Bagian 3 menunjuk rancangan versi 2 untuk canvas.

## 1. Skema v1

```mermaid
erDiagram
    PRACTICE_PRESET ||--o{ PROJECT : "SET NULL"
    PROJECT ||--o{ RECORDING_SESSION : "SET NULL"
    RECORDING_SESSION ||--o{ TIMELINE_MARKER : "CASCADE"
    DOWNLOADED_MODEL {
        string modelId PK
    }
```

| Tabel | Isi | Catatan |
|---|---|---|
| `practice_presets` | Preset bawaan (Presentasi, Voice Acting, Menyanyi) dan preset pribadi: alat yang aktif, target durasi awal | `isBuiltIn` membedakan bawaan dari buatan pengguna |
| `projects` | Judul, deskripsi, naskah, target durasi, satu referensi (`referenceType`, `referenceFileName`, `referenceDisplayName`) | Satu project hanya punya satu referensi. Dihapusnya preset tidak menghapus project |
| `recording_sessions` | Mode (`PRACTICE` atau `STUDIO_RECORD`), nama file mentah dan hasil Studio, 48 kHz mono, durasi, durasi bicara, rasio jeda, puncak waveform (CSV), status analisis, model dan preset DSP yang dipakai, LUFS, peak, nilai diri, catatan | Dihapusnya project tidak menghapus sesi, supaya rekaman tetap ada di Riwayat |
| `timeline_markers` | Marker relatif terhadap WAV: `LONG_PAUSE`, `USER_NOTE`, `SECTION_MARKER`; sumber `SYSTEM` atau `USER` | Ikut terhapus bersama sesinya |
| `downloaded_models` | Status paket Peredam Noise: ukuran, SHA-256, status, waktu unduh, galat terakhir | |

CRUD yang ada: project (buat, ubah, hapus, daftar), preset pribadi, sesi (rekam, ubah catatan, hapus, daftar dan filter di Riwayat), marker (catatan manual). Ini yang memenuhi syarat CRUD tugas ([[06-Project-Management/02-Decision-Log|D-032]]); perlu diverifikasi di perangkat.

### Catatan desain

- Durasi disimpan sebagai `Long` milidetik dan dihitung dari frame PCM yang tertulis ke WAV.
- `waveformPeaksCsv` cukup untuk saat ini. Bila resolusi atau jumlah sesi membesar, pertimbangkan format biner atau tabel terpisah.
- Status analisis (`AnalysisStatus`) dan `analysisErrorCode` membuat sesi tetap bisa dibuka walau analisis gagal.
- Sebagian teks Indonesia (nama preset bawaan, label) tersimpan di database dan akan membeku pada satu bahasa. Rencana dua bahasa (D-034) mengharuskan menyimpan kunci dan menerjemahkan saat ditampilkan (issue #9).

## 2. Storage dan privasi

- Rekaman: `filesDir/recordings/`. Paket Peredam Noise: `filesDir/models/`. Keduanya di direktori privat aplikasi, jadi tidak memerlukan izin storage eksternal.
- Backup: `android:allowBackup="false"`, ditambah `backup_rules.xml` (Android 11 ke bawah) dan `data_extraction_rules.xml` (Android 12+) yang mengecualikan semua domain dari cloud backup dan device transfer (D-009). Uji backup dan restore belum dilakukan.
- `ON DELETE CASCADE` hanya menghapus baris di Room, bukan file. `AudioFileManager` dan repository harus menghapus file setelah transaksi berhasil.
- Rekaman yang dibatalkan atau berdurasi di bawah 1 detik dihapus langsung.
- **Risiko yang sudah ditangani (#7, PR #25):** WAV yang tidak punya sesi karena proses mati saat merekam tidak lagi dihapus. `recoverOrphanRecordings` memperbaiki header dari panjang file dan membuat sesi "Rekaman dipulihkan" (mode Latihan, tanpa proyek, analisis `PENDING`) bila durasinya minimal 1 detik. WAV di bawah 1 detik dan file yang lebih kecil dari satu header dihapus, file yang bukan WAV PCM 16-bit dibiarkan. Skema tidak berubah.

## 3. Rencana v2 untuk canvas

Canvas membutuhkan tabel baru dan migrasi dari v1 (issue #1): halaman, tampilan alat, Media Library per project, dan relasi Session→Take. Rancangannya ada di:

- [[02-Architecture/06-Project-dan-Media-Library|Project dan Media Library]]: hybrid storage, Copy dan Link, identitas file terpisah dari tampilan.
- [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi|Alat, tampilan dan sinkronisasi]]: Tool Registry, Linked Tool.
- [[01-Product/05-Sesi-Rekaman-dan-Studio|Sesi, rekaman dan Studio]]: Project → Session → Take.

Syarat migrasi: skema v1 diekspor dan diuji lewat `room-testing` (issue #11), sesi lama menjadi sesi dengan satu take, dan tidak ada data pengguna yang hilang.
