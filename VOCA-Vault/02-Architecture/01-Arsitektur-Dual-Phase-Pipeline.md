---
title: "Arsitektur Dual-Phase Pipeline — VOCA"
tags: [voca, architecture, audio, dsp, stt]
status: needs-review
---

# Arsitektur Dual-Phase Pipeline

Kembali ke [[README|Beranda VOCA]].

## 1. Mengapa Harus Dua Fase?

Menjalankan model *Speech-to-Text* (Whisper) secara *real-time* per detik bersamaan dengan perekaman audio di ponsel Android kelas menengah adalah resep kegagalan: konsumsi RAM melonjak, perangkat cepat panas (*thermal throttling*), dan UI indikator suara menjadi patah-patah.

Oleh karena itu, VOCA membagi pemrosesan menjadi **Jalur Real-Time (Ringan, DSP Murni)** dan **Jalur Pasca-Rekam (Berat, Edge AI STT)**.

---

## 2. Diagram Alur Data (Mermaid)

```mermaid
flowchart TD
    MIC[Mikrofon Perangkat] --> AR["AudioRecord<br/>(PCM 16-bit, 16 kHz, Mono)"]

    AR -->|Tiap 50-100 ms| RT_SPLIT((Split Stream))

    subgraph FASE1["Fase 1: Real-Time (Saat Merekam)"]
        RT_SPLIT --> CAL["Noise Floor Calibration<br/>(2 Detik Awal)"]
        CAL --> DSP["DspAnalyzer (Kotlin Murni)<br/>RMS • VAD • Pitch YIN • Deteksi Gumaman"]
        DSP --> FLOW["StateFlow<br/>(Amplitudo, Peringatan Live, Buffer Marker)"]
        FLOW --> UI_LIVE["UI Mode Latihan<br/>(Waveform Live + Cue Cards + Timer)"]
        RT_SPLIT --> WAV["WavFileWriter<br/>(Tulis Header + PCM Frames)"]
        WAV --> STORAGE["filesDir/recordings/*.wav"]
    end

    UI_LIVE -->|User Tekan Stop| STOP[Finalisasi File .wav & Durasi Akurat]
    STORAGE --> STOP

    subgraph FASE2["Fase 2: Pasca-Rekam (Dispatchers.Default)"]
        STOP --> STT["OnDeviceSttEngine opsional<br/>(runtime/model dipilih setelah PoC)"]
        DSP -.->|Marker DSP tervalidasi + kandidat| EVAL
        STT -->|Jika PoC lulus: transkrip + segmen waktu| EVAL["EvaluatorEngine<br/>WPM kondisional • Kandidat filler leksikal"]
        EVAL --> ROOM[(Room Database<br/>Session + TimelineMarker)]
    STOP -.->|PoC gagal / STT tidak tersedia| DSP_ONLY["Fallback Pure-DSP<br/>Tanpa WPM / filler leksikal"]
    DSP_ONLY --> ROOM
    end

    ROOM --> REVIEW["Layar Review & Playback<br/>(Media3 ExoPlayer + Canvas Waveform Interaktif)"]
```

---

## 3. Penjelasan Tiap Tahap

### Fase 0: Kalibrasi Kebisingan Ruangan (2 Detik Pra-Rekam)
* Sebelum hitung mundur presentasi dimulai, `AudioRecord` mendengarkan suara ruangan selama **2 detik** untuk mengukur *ambient noise floor* (suara AC, kipas angin, jalanan).
* Nilai *baseline* RMS ini menentukan ambang batas dinamis bagi *Voice Activity Detection* (VAD) sehingga suara kipas angin tidak keliru dibaca sebagai pembicara yang terus berbicara.

### Fase 1: *Real-Time Pipeline* (Selama Sesi Berjalan)
* **Format Input Terkunci:** `PCM 16-bit, 16.000 Hz (16 kHz), Mono`. Format ini cocok dengan input yang umumnya dipakai Whisper. Namun jangan mengasumsikan perangkat selalu memberikan jalur capture native 16 kHz tanpa konversi internal; verifikasi `AudioRecord` yang berhasil diinisialisasi dan header WAV yang benar pada perangkat uji.
* **Penanganan Pause/Resume Anti *Time-Drift*:** Saat dijeda (*paused*), `AudioRecord` berhenti menulis *frame* baru ke `WavFileWriter`. Durasi file audio yang terekam dihitung secara deterministik dari total byte PCM yang tertulis. Ini tidak otomatis sama dengan waktu latihan nyata jika Pause menghentikan penulisan audio:
  $$\text{Durasi (detik)} = \frac{\text{Total Byte PCM}}{16000 \times 2}$$
* **Output Live ke UI:** Mengirimkan nilai amplitudo ternormalisasi (0.0f–1.0f) untuk grafik *waveform* langsung, serta peringatan halus (misal: *"Suara terlalu pelan"* atau *"Jeda panjang"*).

### Fase 2: *Post-Recording Pipeline* (Pasca-Rekam)
* Saat tombol **Selesai** ditekan, `WavFileWriter` memperbarui ukuran *header* RIFF/WAV lalu menutup berkas.
* Aplikasi menampilkan layar pemrosesan singkat (*"Menganalisis rekaman presentasi Anda..."* dengan animasi progres; target performa yang harus diukur pada perangkat sasaran; jangan tampilkan estimasi waktu tetap sebelum benchmark tersedia).
* Jika hasil PoC memenuhi ambang, `OnDeviceSttEngine` membaca file `.wav` dan menghasilkan transkrip Bahasa Indonesia beserta *timestamp* segmen. Jika tidak, tahap STT dilewati; sesi tetap direview menggunakan hasil DSP yang sudah tervalidasi.
* `EvaluatorEngine` menggabungkan metrik yang tersedia, tanpa menjadikan STT sebagai ketergantungan untuk menyimpan sesi atau membuka playback:
  1. **Marker DSP (Fase 1):** Jeda hening (`LONG_PAUSE`), level rekaman relatif rendah (`TOO_QUIET`), dan kandidat prosodi/segmen voiced (`PROSODY_CANDIDATE`, `FILLER_ACOUSTIC_CANDIDATE`) bila lolos validasi.
  2. **Marker STT (Fase 2):** Kandidat kata/frasa pengisi (`FILLER_LEXICAL_CANDIDATE`) serta WPM sesi bila kualitas transkrip dan definisi durasi memenuhi acceptance criteria.
* Hasil yang tersedia disimpan ke Room Database dan pengguna diarahkan ke **Layar Review**. Status analisis harus merekam apakah STT selesai, gagal, atau dilewati.

---

## 4. Antisipasi "Jebakan Whisper Terlalu Pintar"

> [!warning] Risiko disfluency pada hasil Whisper
> Model ASR dapat menormalkan, mengubah, atau melewatkan sebagian disfluency (misalnya *"eee"*, *"hmm"*, pengulangan, atau kata yang terputus). Perilakunya bergantung pada model, bahasa, rekaman, dan decoding; jangan menganggap semua filler pasti dihapus atau pasti dipertahankan. Uji dengan rekaman Bahasa Indonesia yang dianotasi.

**Solusi Arsitektural VOCA:**
VOCA **tidak mengandalkan STT untuk menangkap gumaman vokal**. Deteksi *filler* dibagi dua jalur komplementer:
1. **`FILLER_ACOUSTIC_CANDIDATE` (Ditandai oleh DSP di Fase 1):** Menandai segmen bersuara (*voiced*) berdurasi $> 350\text{ ms}$ dengan pola akustik tertentu. Ini hanya kandidat untuk ditinjau, bukan deteksi filler definitif; vokal panjang biasa, penekanan kata, dan gumaman lain dapat memiliki ciri serupa.
2. **`FILLER_LEXICAL_CANDIDATE` (Diusulkan dari STT di Fase 2):** Mengusulkan kata/frasa yang berpotensi menjadi filler dari transkrip. Kata kontekstual seperti *"terus"*, *"kayak"*, *"gitu"*, dan *"maksud saya"* perlu penilaian konteks atau konfirmasi pengguna.


## 5. Jam waktu yang harus dibedakan

Arsitektur saat ini menggunakan jumlah frame PCM untuk menghindari *timer drift*. Itu benar untuk mengetahui durasi berkas WAV, tetapi belum menyelesaikan definisi durasi presentasi.

| Nilai waktu | Definisi | Kegunaan |
|---|---|---|
| `recordedAudioDurationMs` | Total frame PCM yang benar-benar ditulis ke WAV | Timeline playback dan durasi konten audio. |
| `activeSessionDurationMs` | Akumulasi waktu sesi ketika status aktif; perilaku saat tombol Pause harus didefinisikan eksplisit (rekomendasi: manual Pause menghentikan timer target) | Waktu latihan yang dipakai menghitung WPM sesi dan membandingkan target. |
| `wallClockDurationMs` | Selisih waktu Mulai–Selesai, termasuk semua interval Pause | Audit durasi nyata; bukan otomatis metrik tempo bicara. |
| `activeSpeakingDurationMs` | Estimasi waktu voiced menurut VAD | Perkiraan articulation rate; bukan pengganti durasi presentasi. |

Jika Pause menghentikan capture, interval Pause tidak muncul di WAV. Marker playback sebaiknya memakai timeline WAV; simpan offset interval Pause hanya bila UI juga perlu menampilkan posisi pada wall-clock timeline. Natural silence ketika status RECORDING tetap menjadi bagian durasi rekaman.

## 6. Batas interpretasi metrik

- RMS/dBFS mengukur level sinyal digital relatif pada jalur mikrofon, bukan SPL akustik atau seberapa keras suara terdengar oleh audiens. Gunakan label seperti **level rekaman rendah** kecuali kalibrasi perangkat dan jarak mikrofon sudah dikendalikan.
- Pisahkan WPM sesi dan articulation rate: rekomendasi awal, WPM sesi = jumlah kata transkrip ÷ durasi sesi aktif (natural silence tetap dihitung, manual Pause dihentikan); articulation rate = jumlah kata ÷ estimasi active speaking duration. Ini perlu disetujui sebagai definisi produk dan diuji, bukan dianggap standar universal.
- Whisper segment timestamps tidak boleh otomatis diperlakukan sebagai timestamp setiap kata. Presisi marker kata harus dibuktikan melalui fitur word alignment atau metode tambahan.
