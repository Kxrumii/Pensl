---
title: "Skema Database Room & Manajemen Storage — VOCA"
tags: [voca, database, room, storage, privacy]
status: needs-review
---

# Skema Database Room & Manajemen Storage Lokal

Kembali ke [[README|Beranda VOCA]].

## 1. Entity Relationship Diagram (Mermaid)

```mermaid
erDiagram
    SCRIPT_ENTITY ||--o{ CUE_CARD_ENTITY : "memiliki (CASCADE)"
    SCRIPT_ENTITY ||--o{ SESSION_ENTITY : "memiliki (CASCADE)"
    SESSION_ENTITY ||--o{ TIMELINE_MARKER_ENTITY : "memiliki (CASCADE)"

    SCRIPT_ENTITY {
        long id PK
        string title
        string description
        int targetDurationSec
        long createdAt
        long updatedAt
    }

    CUE_CARD_ENTITY {
        long id PK
        long scriptId FK
        int orderIndex
        string heading
        string bodyText
    }

    SESSION_ENTITY {
        long id PK
        long scriptId FK
        string audioFilePath
        long recordedAudioDurationMs
        long activeSessionDurationMs
        long wallClockDurationMs
        long activeSpeakingDurationMs
        float wpm
        int acousticCandidateCount
        int lexicalFillerCandidateCount
        float pauseRatio
        string transcriptText
        string waveformPeaksJson
        string analysisStatus
        string analysisVersion
        string sttModelVersion
        int sampleRateHz
        int channelCount
        int selfRating
        string generalNotes
        long createdAt
    }

    TIMELINE_MARKER_ENTITY {
        long id PK
        long sessionId FK
        long timestampMs
        long durationMs
        string type
        string label
    }
```

---

## 2. Detail Skema & Penjelasan Kolom Penting

1. **`ScriptEntity`** *(Proyek Presentasi)*
   * Menyimpan judul presentasi (contoh: *"Sidang Proposal Skripsi"*), deskripsi singkat, dan `targetDurationSec` (wajib $> 0$).
   * Dapat memiliki 0 atau lebih `CueCardEntity` (mendukung mode latihan bebas tanpa kartu maupun mode latihan dengan *cue cards*).
2. **`CueCardEntity`** *(Kartu Poin / Naskah)*
   * Terhubung ke `ScriptEntity` dengan `ForeignKey.CASCADE`.
   * Kolom `orderIndex` menyimpan urutan kartu yang persisten saat pengguna memindahkan posisi kartu.
3. **`SessionEntity`** *(Sesi Rekaman & Hasil Analisis)*
   * `recordedAudioDurationMs`: Durasi WAV berdasarkan total frame PCM yang tertulis; timeline ini tidak menghitung interval manual Pause.
   * `activeSessionDurationMs`: Durasi sesi yang dipakai untuk target dan WPM; rekomendasi awal mengecualikan manual Pause tetapi tetap menghitung jeda alami saat rekaman berjalan. Konfirmasi definisi ini di Decision Log.
   * `wallClockDurationMs`: Selisih waktu Mulai–Selesai termasuk manual Pause, bila dibutuhkan untuk analisis sesi.
   * `activeSpeakingDurationMs`: Estimasi durasi voiced dari VAD; dipakai untuk articulation rate dan bergantung pada akurasi VAD.
   * `wpm`: Nullable; hitung hanya bila transkrip dan definisi durasi layak.
   * `acousticCandidateCount` dan `lexicalFillerCandidateCount`: Nullable/kandidat, bukan hitungan filler final sebelum precision/recall tervalidasi. Jangan simpan `monotoneScore` 0–100 sebagai metrik resmi sebelum formula dan validasinya tersedia.
   * `pauseRatio`: Persentase waktu hening terhadap total durasi (0.0–1.0).
   * `waveformPeaksJson`: Daftar ringkas ~150–300 angka puncak amplitudo (disimpan sebagai JSON array atau string *comma-separated*) agar layar Review bisa langsung menggambar *waveform* di `Canvas` secara instan tanpa perlu membaca ulang seluruh file `.wav` dari penyimpanan!
   * `selfRating` (nullable 1–5) & `generalNotes`: Menyimpan refleksi mandiri pengguna pasca-latihan.
4. **`TimelineMarkerEntity`** *(Penanda Anomali Otomatis & Catatan Manual)*
   * Menyatukan penanda otomatis hasil DSP/STT dan catatan *timestamp* manual dalam satu model linimasa sehingga mudah dirender pada *seek bar / waveform* dengan kode warna berbeda:
     * `FILLER_ACOUSTIC_CANDIDATE` (Kuning/Oranye — segmen voiced panjang yang perlu ditinjau, bukan bukti filler)
     * `FILLER_LEXICAL_CANDIDATE` (Oranye — kata/frasa yang diusulkan STT; kata kontekstual perlu review)
     * `LONG_PAUSE` (Biru/Ungu — jeda hening $> 1,5\text{ detik}$)
     * `PROSODY_CANDIDATE` (Abu-abu — segmen fitur pitch yang perlu ditinjau, bukan skor monoton final)
     * `TOO_FAST` / `TOO_SLOW` (Merah — segmen WPM keluar dari batas wajar)
     * `USER_NOTE` (Hijau/Primer — catatan *timestamp* manual yang diketik pengguna saat memutar ulang)

---

## 3. Manajemen File Lokal & Privasi Storage

* **Direktori Privat Terkunci:**
  * Rekaman audio: `context.filesDir/recordings/voca_<sessionId>_<timestamp>.wav`
  * Model STT lokal: `context.filesDir/models/whisper-tiny-int8/`
* **Tanpa Izin Storage Eksternal:** Karena menggunakan `filesDir` internal aplikasi, VOCA **tidak membutuhkan** `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, maupun `READ_MEDIA_AUDIO`.
* **Anti *Orphan File*:**
  * Relasi `ON DELETE CASCADE` hanya menghapus baris di Room; operasi itu **tidak menghapus file audio di filesystem**. `SessionRepository`/`AudioFileManager` harus mengorkestrasi penghapusan: ambil daftar path yang berada di direktori privat aplikasi, hapus record dalam transaksi Room, lalu hapus file setelah transaksi berhasil; sediakan rekonsiliasi untuk file yatim bila proses berhenti di tengah.
  * Jika rekaman dibatalkan pengguna atau berdurasi $< 1\text{ detik}$, file `.wav` sementara wajib langsung dihapus.
* **Pencegahan Kebocoran ke *Auto Backup* Google:**
  * File `.wav` 16 kHz Mono berukuran ~1,9 MB per menit, dan model STT berukuran ~40–75 MB.
  * Wajib menentukan kebijakan backup untuk **seluruh data pengguna**, bukan hanya folder audio dan model. Room database memuat transkrip, judul proyek, dan catatan yang dapat sama sensitifnya dengan audio. Jika klaim produk adalah tidak ada data latihan yang keluar dari perangkat, kecualikan juga database/metadata yang relevan dari cloud backup; bila backup lokal/perangkat-ke-perangkat tetap diizinkan, pisahkan aturan cloud backup dan device transfer secara eksplisit. Gunakan `fullBackupContent` untuk Android 11 ke bawah dan `dataExtractionRules` untuk Android 12 ke atas, lalu uji hasil backup/restore.


## 4. Catatan desain skema yang perlu diselesaikan

- Simpan durasi sebagai `Long` milidetik. Pisahkan `recordedAudioDurationMs`, `activeSessionDurationMs`, dan opsional `wallClockDurationMs`; definisi WPM harus merujuk secara eksplisit pada durasi yang dipilih.
- Timestamp `TimelineMarkerEntity` sebaiknya relatif terhadap WAV agar seek selalu konsisten. Simpan pemetaan offset hanya bila fitur perlu menampilkan wall-clock timeline setelah Resume.
- Tambahkan status pemrosesan (`PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`) dan kode/pesan error yang aman agar sesi tetap dapat dibuka ketika STT gagal. Sesi dan playback tidak boleh bergantung pada keberhasilan analisis.
- Pertimbangkan `modelVersion`, `analysisVersion`, `sampleRateHz`, dan `channelCount` untuk reproducibility hasil analisis.
- Jika kata filler perlu diberi timestamp yang presisi, skema marker harus mendukung timestamp kata/word alignment; timestamp segmen Whisper belum tentu menunjuk waktu tepat untuk setiap kata.
- Hindari menyimpan absolute path yang dapat dimanipulasi. Simpan nama file/relative path yang dikelola `AudioFileManager`, validasi canonical path sebelum operasi hapus.
- `waveformPeaksJson` layak untuk prototipe, tetapi format binary/packed atau tabel terpisah dapat lebih efisien bila jumlah sesi dan resolusi waveform membesar.
- Tentukan apakah `USER_NOTE` tetap berada di `TimelineMarkerEntity` atau dipisahkan menjadi entitas catatan. Jika tetap digabung, sediakan source/type dan validasi kolom wajib.
