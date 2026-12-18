---
title: "Skema database Room dan manajemen storage — VOCA"
type: architecture
status: needs-review
updated: 2026-12-18
tags: [voca, database, room, storage, privacy]
---

# Skema database Room dan manajemen storage

Kembali ke [[README|Beranda VOCA]].

Bagian 1 dan 2 menggambarkan skema awal (Room versi 1). Bagian 3 dan 4 mencatat perubahan versi 2 untuk canvas dan versi 3 untuk opsi Timer. Skema saat ini diekspor di `app/schemas/` (versi 3).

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
| `downloaded_models` | Status model Noise Reduction: ukuran, SHA-256, status, waktu unduh, galat terakhir | |

CRUD yang ada: project (buat, ubah, hapus, daftar), preset pribadi, sesi (rekam, ubah catatan, hapus, daftar dan filter di Riwayat), marker (catatan manual). Ini yang memenuhi syarat CRUD tugas ([[06-Project-Management/02-Decision-Log|D-032]]); perlu diverifikasi di perangkat.

### Catatan desain

- Durasi disimpan sebagai `Long` milidetik dan dihitung dari frame PCM yang tertulis ke WAV.
- `waveformPeaksCsv` cukup untuk saat ini. Bila resolusi atau jumlah sesi membesar, pertimbangkan format biner atau tabel terpisah.
- Status analisis (`AnalysisStatus`) dan `analysisErrorCode` membuat sesi tetap bisa dibuka walau analisis gagal.
- Sebagian teks Indonesia (nama preset bawaan, label) tersimpan di database dan akan membeku pada satu bahasa. Rencana dua bahasa (D-034) mengharuskan menyimpan kunci dan menerjemahkan saat ditampilkan (issue #9).

## 2. Storage dan privasi

- Rekaman: `filesDir/recordings/`. Model Noise Reduction: `filesDir/models/`. Keduanya di direktori privat aplikasi, jadi tidak memerlukan izin storage eksternal.
- Backup: `android:allowBackup="false"`, ditambah `backup_rules.xml` (Android 11 ke bawah) dan `data_extraction_rules.xml` (Android 12+) yang mengecualikan semua domain dari cloud backup dan device transfer (D-009). Uji backup dan restore belum dilakukan.
- `ON DELETE CASCADE` hanya menghapus baris di Room, bukan file. `AudioFileManager` dan repository harus menghapus file setelah transaksi berhasil.
- Rekaman yang dibatalkan atau berdurasi di bawah 1 detik dihapus langsung.
- **Risiko yang sudah ditangani (#7, PR #25):** WAV yang tidak punya sesi karena proses mati saat merekam tidak lagi dihapus. `recoverOrphanRecordings` memperbaiki header dari panjang file dan membuat sesi "Rekaman dipulihkan" (mode Latihan, tanpa proyek, analisis `PENDING`) bila durasinya minimal 1 detik. WAV di bawah 1 detik dan file yang lebih kecil dari satu header dihapus, file yang bukan WAV PCM 16-bit dibiarkan. Skema tidak berubah.

## 3. Skema v2 untuk canvas (issue #1)

Migrasi v1 ke v2 additive: tidak ada tabel atau kolom lama yang diubah atau dihapus. Skema diekspor ke `app/schemas/.../2.json` dan diuji dengan `MigrationTestHelper` (`VocaMigrationTest`).

| Tabel | Isi | Relasi |
|---|---|---|
| `project_pages` | Halaman project: urutan (`position`) dan judul. Judul kosong berarti judul bawaan "Halaman N" yang dirender dari resource | Project dihapus: halaman ikut terhapus (CASCADE) |
| `page_tools` | Alat di halaman: jenis, urutan slot, ukuran (S, M, L, Penuh), dan state per jenis di kolom bertipe: teks dan ukuran font, target dan mode timer, nama berkas media dan nama tampilnya, tautan ke Timer sumber | Halaman dihapus: alat ikut terhapus (CASCADE) |
| `practice_sessions` | Sesi latihan: project, halaman, snapshot target durasi, waktu mulai dan selesai. Judul tidak disimpan | Project dihapus: `projectId` menjadi null |
| `recording_sessions` (kolom baru) | `sessionId` dan `takeIndex`, keduanya nullable. Satu baris `recording_sessions` adalah satu take | Rekaman lama, Studio, dan Quick Record tetap berdiri sendiri (`sessionId` null) |

Keputusan desain:

- State alat memakai kolom bertipe, bukan JSON, supaya migrasi cukup SQL dan tidak bergantung pada JSON1 SQLite di API rendah.
- Tiap project lama dipetakan ke satu halaman bawaan berisi Timer (dari target durasi), Text (dari naskah), dan alat referensi (PDF, Gambar, atau Audio). Referensi video belum punya alat di v1 sehingga tidak dipetakan; kolom lamanya di `projects` tetap utuh.
- Media alat selalu salinan di `filesDir/references/` milik alat itu sendiri (mode Copy). Menghapus alat atau halaman menghapus berkasnya. Menduplikat halaman menyalin berkasnya. Link dan Relink ditunda ke v1.1.
- Halaman terakhir project tidak bisa dihapus: project selalu punya minimal satu halaman.
- Linked Timer: satu Timer sumber boleh dilihat oleh beberapa tampilan di halaman yang sama. Tidak ada rantai (sumber tidak boleh ikut menaut).
- DAO project dan preset memakai `@Upsert`, bukan `REPLACE`. REPLACE menghapus baris lama dulu sehingga aksi foreign key ikut jalan: menyimpan ulang project dari editor sempat menghapus halaman dan melepas `projectId` rekaman. Ada tes yang menjaganya (`CanvasRepositoryTest`).

## 4. Skema v3 untuk opsi Timer (issue #50)

Migrasi v2 ke v3 additive: satu kolom baru, `page_tools.timerStartsWithRecording` (`INTEGER NOT NULL DEFAULT 1`), lewat `MIGRATION_2_3`. Skema diekspor ke `app/schemas/.../3.json`. Kolom ini menentukan apakah Timer atau Stopwatch ikut mulai, jeda, dan berhenti bersama rekaman. Timer yang tertaut ke timer lain mengikuti timer sumbernya dan tidak memakai kolom ini. Keputusannya ada di D-050.

Rancangan lengkap canvas ada di:

- [[02-Architecture/06-Project-dan-Media-Library|Project dan Media Library]]: hybrid storage, Copy dan Link, identitas file terpisah dari tampilan.
- [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi|Alat, tampilan dan sinkronisasi]]: Tool Registry, Linked Tool.
- [[01-Product/05-Sesi-Rekaman-dan-Studio|Sesi, rekaman dan Studio]]: Project → Session → Take.
