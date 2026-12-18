---
title: "Visi Produk & Diferensiasi Pasar — VOCA"
tags: [voca, product, market-analysis, aso]
status: needs-review
---

# Visi Produk & Diferensiasi Pasar

Kembali ke [[README|Beranda VOCA]].

## 1. Masalah Nyata yang Diselesaikan
Mahasiswa (sidang skripsi, seminar proposal, presentasi kelas) maupun pekerja profesional sering berlatih berbicara hanya dengan membaca *slide* di depan cermin atau merekam diri di perekam suara bawaan. Cara tersebut gagal menjawab empat pertanyaan objektif paling krusial saat presentasi:

1. **Apakah tempo bicara saya terlalu cepat atau terlalu lambat?** (WPM / *Words Per Minute*)
2. **Seberapa sering saya menyelipkan kata pengisi (*filler words*)?** (*"eee..."*, *"hmmm..."*, *"terus"*, *"kayak"*, *"apa ya"*, *"anu"*)
3. **Apakah suara saya terdengar datar/monoton atau terlalu pelan di bagian tertentu?**
4. **Di detik mana saya mengalami jeda hening canggung (*dead air*) karena lupa materi?**

---

## 2. Peta Kompetitor Awal (Perlu Verifikasi)

> **Catatan validitas:** daftar di bawah adalah hipotesis riset awal dari draf yang diterima, bukan hasil benchmark kompetitor yang sudah terdokumentasi. Tambahkan tautan produk, tanggal pemeriksaan, harga/fitur aktual, bahasa yang didukung, kebijakan privasi, dan bukti sebelum menjadikan kesimpulan ini dasar strategi.

| Kompetitor | Kelebihan Utama | Kelemahan & Celah bagi VOCA |
|---|---|---|
| **Orai** | Analisis *filler*, kecepatan, energi suara, dan kurikulum latihan lengkap. | Fokus **Bahasa Inggris**, wajib kirim audio ke *cloud*, fitur inti berbayar langganan. |
| **Yoodli** | Analisis berbasis AI sangat detail, termasuk kontak mata via kamera. | Berbasis *cloud* (wajib internet & akun), mahal, tidak dioptimalkan untuk pola bicara Bahasa Indonesia. |
| **Speeko** | Umpan balik intonasi dan modul pelatihan terstruktur. | Dominan Bahasa Inggris, ekosistem berbayar, ketergantungan server. |
| **Stimuler AI / speaking.app** | Penilaian berbasis LLM & evaluasi pengucapan. | Biaya langganan tinggi (hingga ~$19,99/bulan), fokus pelatihan *speaking* Bahasa Inggris (IELTS/bisnis). |
| **Perekam Suara Bawaan** | Gratis, luring, ringan. | Tidak memiliki konteks presentasi (*cue cards*, target durasi) dan **nol analisis bicara**. |

---

## 3. Posisi Produk yang Diajukan (Hipotesis)

**VOCA** memposisikan diri pada celah yang tidak digarap pemain global:
* **Khusus Bahasa Indonesia:** Kalibrasi kamus *filler* leksikal Indonesia dan metrik WPM yang sesuai dengan karakter silabel Bahasa Indonesia (ambang awal untuk eksperimen; rentang yang nyaman perlu diuji pada konteks presentasi dan bukan dianggap standar universal).
* **Pemrosesan *On-Device* & *Privacy-First*:** Audio dan analisis inti dirancang untuk diproses lokal, tanpa mengunggah rekaman ke server. Namun, pengunduhan model pertama kali atau distribusi asset melalui Play dapat memerlukan koneksi internet. Klaim “sepenuhnya offline” hanya boleh dipakai setelah delivery model, manifest gabungan, SDK, backup, dan seluruh aliran data diverifikasi.
* **Gratis & Tanpa Akun:** Tidak perlu registrasi, tidak ada *paywall*, tidak ada iklan yang mengganggu konsentrasi latihan.
* **Analisis Hibrida (Otomatis + Mandiri):** Mesin DSP & STT menandai anomali pada *waveform* secara otomatis, sementara pengguna tetap bisa menambahkan catatan *timestamp* pribadi dan skor refleksi mandiri.

---

## 4. Identitas Merek & Optimasi Play Store (ASO)

> [!warning] Batas Karakter Google Play Store
> Judul aplikasi di Google Play maksimal **30 karakter**. Jangan hanya mengunggah kata `VOCA` sendirian karena pengguna baru tidak akan mencarinya secara organik.

* **Nama Merek:** `VOCA`
* **Rekomendasi Judul Play Store:**
  * Opsi 1: `VOCA: Pelatih Presentasi` *(24 karakter — tegas & jelas)*
  * Opsi 2: `VOCA: Latihan Presentasi Audio` *(30 karakter — penuh kata kunci)*
* **Saran *Package Name* (`applicationId`):** `com.<namatim>.voca` *(Contoh: `com.vocaapp.coach` atau `id.voca.coach` — wajib cek ketersediaan di Play Store sebelum mendaftarkan draf Play Console karena `applicationId` tidak dapat diubah setelah dibuat).*
* **Target Pengguna Utama:** Mahasiswa (latihan sidang/presentasi), pencari kerja (latihan wawancara), dan pekerja/pengajar berbahasa Indonesia.


## 5. Validasi yang masih dibutuhkan

- Tentukan satu persona primer. Mahasiswa sidang/seminar dapat menjadi fokus awal; pencari kerja dan profesional sebaiknya diperlakukan sebagai persona sekunder sampai kebutuhan mereka diuji.
- Lakukan 5–8 wawancara singkat atau uji konsep dengan calon pengguna. Cari tahu apakah masalah utama mereka adalah tempo, filler, jeda, intonasi, atau kesulitan menyusun materi.
- Uji apakah orang membutuhkan *cue cards*, naskah penuh, atau teleprompter otomatis. Ketiganya bukan fitur yang sama.
- Buat benchmark kompetitor berbasis sumber primer dan tandai tanggal harga/fitur diperiksa. Jangan mengklaim pesaing wajib cloud atau tidak mendukung Bahasa Indonesia tanpa bukti yang masih berlaku.
- Ukur keberhasilan produk lewat perilaku: pengguna memahami feedback, mengidentifikasi bagian yang perlu dilatih, lalu melakukan sesi latihan berikutnya. Jumlah metrik yang tampil bukan ukuran keberhasilan dengan sendirinya.
