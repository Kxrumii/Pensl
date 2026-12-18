---
title: "Spesifikasi Algoritma DSP & STT Lokal — VOCA"
tags: [voca, dsp, stt, sherpa-onnx, whisper, audio]
status: needs-review
---

# Spesifikasi Algoritma DSP & STT Lokal (*On-Device*)

Kembali ke [[README|Beranda VOCA]].

## 1. Rancangan DSP Murni Kotlin (`:core-dsp`) — Eksperimental

Seluruh sinyal diproses per jendela (*frame*) berukuran **512 atau 1024 sampel** pada *sample rate* **16.000 Hz** (durasi ~32–64 ms per *frame*).

### A. Kalibrasi *Noise Floor* (2 Detik Awal)
* Kumpulkan nilai RMS dari 2 detik pertama sebelum pengguna mulai berbicara.
* Hitung median/rata-rata RMS sebagai $RMS_{\text{noise}}$.
* Tetapkan ambang deteksi bicara adaptif:
  $$T_{\text{speech}} = \max(RMS_{\text{noise}} \times 2.2,\; T_{\text{min}})$$
  *(Di mana $T_{\text{min}}$ adalah konstanta batas bawah agar ruangan super hening tidak memicu deteksi suara dari *self-noise* mikrofon).*

### B. RMS (*Root Mean Square*) — Dinamika Volume
Untuk setiap *frame* $x[0..N-1]$ (ternormalisasi ke $[-1.0, 1.0]$):
$$RMS = \sqrt{\frac{1}{N}\sum_{i=0}^{N-1} x[i]^2}$$
* Nilai RMS dikonversi ke skala desibel relatif ($dBFS = 20 \log_{10}(RMS + \epsilon)$) untuk menentukan apakah suara terlalu pelan dibanding ambang bicara nyaman, serta disimpan ringkasannya untuk `waveformPeaksJson`.

### C. VAD (*Voice Activity Detection*) & Jeda Hening (`LONG_PAUSE`)
* Jika $RMS < T_{\text{speech}}$ secara berturut-turut selama **$> 1.500\text{ ms}$** (setelah pembicara sudah mulai mengucapkan kata pertama), tandai sebagai kandidat `LONG_PAUSE`.
* Jika jeda berakhir, simpan ke daftar marker DSP dengan `timestampMs` awal jeda dan `durationMs`.
* Akumulasikan total waktu bersuara sebagai `activeSpeakingDurationMs` (atau durasi detik yang diturunkan untuk tampilan).

### D. Estimasi *Pitch* (YIN / Autokorelasi Ringan) — Kandidat Insight Prosodi
* Hanya dijalankan pada *frame* yang terdeteksi bersuara (*voiced* oleh VAD) untuk menghemat CPU.
* Rentang awal pencarian frekuensi fundamental ($F_0$): **80 Hz – 350 Hz**; ini bukan rentang universal dan harus diuji agar suara di luar rentang tidak dianggap sebagai tidak bersuara (lag $45$ s.d. $200$ sampel pada 16 kHz).
* Hitung standar deviasi $F_0$ dalam satuan **semitone** (skala logaritmik, agar adil bagi suara berat/pria maupun suara tinggi/wanita):
  $$\text{semitone} = 12 \cdot \log_2\left(\frac{F_0}{100}\right)$$
* **Interpretasi:** Jika standar deviasi *pitch* pada jendela 10 detik (atau keseluruhan sesi) di bawah ambang tertentu (misal $< 1.5$ semitone), tandai sebagai kandidat segmen dengan variasi pitch rendah. Jangan langsung menyebutnya monoton atau memberi skor kualitas presentasi sebelum ambang dan interpretasinya divalidasi.

### E. Penanda Kandidat Segmen Voiced Panjang (`FILLER_ACOUSTIC_CANDIDATE`)
* Karakteristik fisik gumaman (*"eeee..."*, *"aaaa..."*, *"hmmm..."*):
  1. Berstatus *voiced* (energi di atas $T_{\text{speech}}$) secara kontinu minimal **350 ms**.
  2. Variasi *pitch* antar-*frame* sangat kecil ($\Delta F_0 < 1.0$ semitone).
  3. Variasi energi (*RMS variance*) relatif datar dan *Zero-Crossing Rate* (ZCR) rendah (membedakan vokal panjang dari bunyi desis *"ssss"*).
* Jika syarat terpenuhi, catat sebagai kandidat `FILLER_ACOUSTIC_CANDIDATE`. Perlu validasi pada sampel ucapan nyata karena fitur tersebut juga muncul pada vokal biasa/penekanan kata dan tidak cukup untuk mengidentifikasi filler secara pasti.

---

## 2. Spesifikasi STT Lokal (`sherpa-onnx` + Whisper INT8)

### A. Pilihan Runtime & Model
* **Runtime:** `sherpa-onnx` menyediakan Android AAR dan binding Kotlin; pendekatan ini mengurangi pekerjaan membangun serta memelihara integrasi JNI sendiri, tetapi kompatibilitas native tetap harus diuji.
* **Model:** **Whisper Tiny (multilingual, kandidat INT8)** sebagai kandidat awal; Whisper Base INT8 hanya dibandingkan bila perangkat uji memadai. Estimasi ukuran model 40–55 MB (Tiny) dan 75–100 MB (Base) adalah perkiraan awal, bukan ukuran artefak yang telah diukur. Catat ukuran file model, ukuran hasil ekstraksi, lisensi, checksum, dan kebutuhan RAM secara terpisah.
* **Parameter Inferensi:** Kunci parameter bahasa ke **`id` (Indonesian)** dan mode **`transcribe`** (bukan `translate`).

### B. Strategi Distribusi Model (Agar Ukuran AAB Tetap Ramping)
Ada dua opsi distribusi resmi—pilih satu saat rapat `VOCA-01`:

1. **Opsi 1 — *In-App Download* Satu Kali (Paling Fleksibel):**
   * Estimasi APK/AAB utama 15–20 MB pada draf belum terbukti. Ukur AAB, base APK, download size, dan installed size pada build yang benar-benar memakai runtime serta ABI yang dipilih.
   * Saat aplikasi pertama kali dibuka, tampilkan layar *onboarding* untuk mengunduh paket model Bahasa Indonesia (~45 MB) dari GitHub Releases / CDN publik, lengkap dengan *progress bar*, tombol *retry*, dan verifikasi **SHA-256 checksum**.
   * *Konsekuensi:* Membutuhkan izin `android.permission.INTERNET` (wajib dijelaskan di Privacy Policy bahwa internet **hanya** untuk mengunduh model AI satu kali, bukan mengirim audio).
2. **Opsi 2 — Google Play Asset Delivery (*Install-Time* / *Fast-Follow*):**
   * Model dibungkus sebagai *asset pack* di dalam `.aab`.
   * *Keunggulan:* Google Play mengelola distribusi *asset pack*, sehingga VOCA tidak perlu mengelola CDN/model downloader sendiri.
   * *Catatan:* Jangan menganggap pemilihan PAD otomatis menghilangkan permission `INTERNET` dari merged manifest atau membuktikan klaim privasi. Audit manifest gabungan, seluruh SDK, dan aliran data. Pengujian lokal membutuhkan `bundletool` agar *asset pack* ikut terpasang; perilaku delivery juga bergantung pada mode install-time, fast-follow, atau on-demand.

### C. Kalkulasi WPM & Deteksi *Filler* Leksikal Bahasa Indonesia
* **WPM (Words Per Minute):**
  $$\text{WPM sesi} = \frac{\text{Total Kata Hasil Transkrip}}{\text{Durasi Sesi Aktif (menit)}}$$
  * Rentang 100–150 WPM dan batas di bawah/atasnya hanya hipotesis awal dari draf, bukan standar universal Bahasa Indonesia. Validasi pada konteks presentasi akademik dan bedakan metrik WPM sesi dari articulation rate sebelum memberi label evaluatif.
* **Kamus *Filler* Leksikal Indonesia (Configurable List):**
  * Frasa multi-kata (dicek lebih dulu): `"apa ya"`, `"apa namanya"`, `"gimana ya"`, `"kayak gitu"`, `"ya gitu"`, `"maksud saya"`, `"jadi gini"`.
  * Kandidat interjeksi yang relatif eksplisit: `"anu"`, `"ehm"`, `"hmm"`, `"eee"`; tetap perlu dicek karena STT dapat menormalkan atau melewatkannya.
  * Kata/frasa kontekstual seperti `"nah"`, `"gitu"`, `"kayak"`, `"terus"`, `"jadi"`, dan `"maksud saya"` tidak boleh dihitung sebagai filler hanya karena cocok dengan daftar. Gunakan konteks kalimat, frekuensi sebagai sinyal tambahan (bukan keputusan final), dan koreksi manual oleh pengguna.

---

## 3. Catatan Kritis Kompatibilitas 16 KB Page Size
Karena `sherpa-onnx` membawa pustaka native (`.so` untuk `arm64-v8a` dan `armeabi-v7a`), **wajib mengunduh rilis `sherpa-onnx` versi terbaru yang sudah dikompilasi dengan alignment 16 KB ELF page size**. Verifikasi ini wajib dilakukan sejak PoC Minggu ke-2 menggunakan Android Studio **APK Analyzer**—jangan menunggu minggu terakhir (`VOCA-15`).


## 4. Catatan Validitas Algoritma DSP

Ambang di atas adalah nilai awal untuk eksperimen, bukan parameter ilmiah yang sudah tervalidasi bagi semua suara dan perangkat.

- **Noise calibration:** dua detik pertama dapat terkontaminasi oleh pengguna yang langsung berbicara, bunyi mendadak, atau perubahan noise. Beri instruksi kepada pengguna, gunakan statistik robust (misalnya median/percentile), dan sediakan mekanisme kalibrasi ulang/penanganan noise berubah.
- **VAD berbasis RMS:** threshold tunggal tidak cukup menangani kebisingan non-stasioner, AGC, jarak mikrofon, dan suara latar. Uji false positive/negative pada ruangan berbeda.
- **Pitch:** tetapkan ukuran window dan hop size secara eksplisit. Window 512/1024 sampel tidak boleh dibiarkan ambigu. Uji suara dengan pitch rendah/tinggi, unvoiced consonants, dan perubahan intonasi.
- **Monotone score:** rumus pemetaan ke 0–100 belum ada. Standar deviasi F0 saja bukan ukuran lengkap prosodi; jangan gunakan skor sebagai evaluasi absolut.
- **Filler acoustics:** `voiced + durasi panjang + F0 stabil + RMS stabil` tidak bisa membedakan filler dari semua vokal berkelanjutan. Perlakukan sebagai kandidat, evaluasi precision/recall pada rekaman berlabel, dan sediakan koreksi manual.
- **Level suara:** dBFS adalah level digital relatif. Perangkat, mic gain, posisi ponsel, dan AGC dapat membuat nilai antarperangkat tidak sebanding.
- **Realtime load:** pembacaan audio, penulisan WAV, DSP, dan update UI harus dipisahkan. Jangan mengirim event UI pada setiap sampel/frame tanpa pembatasan laju.

## 5. Rencana validasi minimum

Gunakan kumpulan rekaman yang diizinkan dan dianonimkan/diambil dengan persetujuan. Variasikan pembicara, perangkat, jarak mikrofon, ruangan, volume, tempo, jeda, dan jenis filler.

| Metrik | Cara ukur | Kriteria sebelum dipromosikan |
|---|---|---|
| VAD | Bandingkan interval voiced dengan anotasi manual | Tetapkan toleransi waktu dan batas false positive/negative. |
| LONG_PAUSE | Bandingkan awal/akhir jeda dengan anotasi | Laporkan precision, recall, dan deviasi timestamp. |
| Pitch | Bandingkan frame voiced dengan referensi/inspeksi | Laporkan kegagalan estimasi dan rentang pitch yang didukung. |
| Filler acoustic | Bandingkan kandidat dengan label manusia | Jangan tampilkan hitungan final jika false positive tinggi. |
| Live performance | Profil CPU, heap, dropped audio frames, dan frame UI | Tidak ada buffer overrun dan tidak mengganggu capture pada perangkat minimum. |
