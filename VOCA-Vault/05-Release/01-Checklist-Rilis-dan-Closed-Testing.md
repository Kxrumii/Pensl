---
title: "Checklist Rilis Play Store & Closed Testing — VOCA"
tags: [voca, playstore, compliance, privacy, security]
status: needs-review
---

# Checklist Publikasi Google Play Store & *Closed Testing*

Kembali ke [[README|Beranda VOCA]].

## 1. Target rilis yang sudah diputuskan

**Publikasi di Google Play Store Production adalah deliverable wajib VOCA.** Pengguna telah mengonfirmasi bahwa akun developer sudah tersedia dan dapat digunakan. Karena itu, `Play Store-ready` (AAB selesai dibuat tetapi belum dipublikasikan) tidak memenuhi target akhir proyek.

Informasi yang masih harus dicatat:

- Jenis akun Play Console: Personal atau Organization.
- Tanggal pembuatan akun developer.
- Apakah akun sudah memperoleh akses Production atau masih memerlukan proses Production access.
- Negara/region distribusi, package name, dan tanggal target publikasi.

**Catatan closed testing:** persyaratan sedikitnya 12 tester yang tetap *opted-in* secara kontinu selama 14 hari sebelum mengajukan akses Production berlaku untuk akun developer personal yang dibuat setelah 13 November 2023. Jangan mengasumsikan persyaratan ini berlaku untuk semua akun. Verifikasi jenis/tanggal akun langsung di Play Console dan dokumentasikan hasilnya. Meskipun tidak diwajibkan untuk akun ini, pengujian melalui track yang sesuai tetap menjadi bagian quality gate sebelum Production.

---

---

## 2. Checklist Kepatuhan Teknis Android 16 (API 36)

- [ ] `compileSdk = 36` dan `targetSdk = 36`. API 36 memerlukan minimal AGP 8.9.1; kunci Gradle/JDK/Kotlin/KSP/Compose pada matriks versi yang telah diuji.
- [ ] **Edge-to-Edge Penuh:** Seluruh layar Compose menangani `WindowInsets` tanpa ada tombol/teks terpotong *status bar*, *camera cutout*, atau *navigation bar*.
- [ ] **Predictive Back:** `android:enableOnBackInvokedCallback="true"` aktif dan dialog konfirmasi keluar saat merekam memakai `BackHandler`.
- [ ] **Adaptive Icon & Splash Screen:** Tersedia layer *foreground*, *background*, dan *monochrome* (Themed Icons) + AndroidX Core SplashScreen API.
- [ ] **R8 / ProGuard:** `isMinifyEnabled = true`, `isShrinkResources = true`, seluruh `Log.d` dibuang pada rilis, dan berkas `mapping.txt` siap diunggah ke Play Console.
- [ ] **Verifikasi 16 KB Page Size (KRITIS):** Cek `app-release.aab` lewat Android Studio **APK Analyzer** untuk memastikan seluruh `.so` (terutama milik `sherpa-onnx`) mendukung alignment 16 KB.
- [ ] **Privasi Backup:** Audio, model, database/transkrip, dan metadata pengguna mengikuti kebijakan backup yang jelas; aturan Android 11 ke bawah dan Android 12+ harus disiapkan sesuai kebutuhan.

---

## 3. Audit Izin Manifest & Deklarasi Data Safety

| Izin Android | Wajib? | Justifikasi Transparan |
|---|---|---|
| `RECORD_AUDIO` | **Ya** | Inti fitur perekaman dan analisis latihan presentasi lokal. |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MICROPHONE` | **Ya** | Menjaga perekaman tetap stabil saat layar terkunci atau pengguna beralih aplikasi sejenak. |
| `POST_NOTIFICATIONS` | **Opsional untuk memulai FGS** (API 33+; minta bila diperlukan agar notifikasi muncul di notification drawer) | Notifikasi tetap wajib disediakan oleh FGS. Jika pengguna menolak `POST_NOTIFICATIONS`, notifikasi FGS dapat tidak terlihat di notification drawer tetapi tetap terlihat di Task Manager; perekaman tidak boleh otomatis diblokir. |
| `INTERNET` | **Kondisional** | **Hanya ada** jika memakai *in-app download* model STT satu kali. Jangan menjanjikan aplikasi tanpa permission internet sebelum memeriksa manifest final dan library delivery yang dipakai. PAD mengelola distribusi asset melalui Google Play; kebutuhan permission harus ditentukan dari implementasi/merged manifest, bukan asumsi. |
| `READ/WRITE_EXTERNAL_STORAGE`, `LOCATION`, `CONTACTS` | **DILARANG** | Tidak relevan dan akan memicu penolakan / pertanyaan ketat dari peninjau Play Store. |

### Ringkasan Jawaban Form *Data Safety* Play Console
* **Apakah aplikasi mengumpulkan atau membagikan data pengguna?** → **Hanya jika audit implementasi dan seluruh SDK membuktikan tidak ada data pengguna yang dikirim ke luar perangkat.** Akses/pemrosesan yang sepenuhnya lokal dan tidak dikirim off-device tidak dihitung sebagai data collection menurut panduan Data Safety. Setiap telemetry, crash reporting, analytics, backup, atau SDK lain harus diaudit sebelum menjawab.
* **Catatan Khusus Audio:** Meskipun aplikasi memproses audio suara pengguna, Google Play menyatakan data yang diproses **100% secara lokal di perangkat dan tidak pernah meninggalkan perangkat** tidak dihitung sebagai "pengumpulan data (*data collection*)". Jelaskan fakta ini secara eksplisit di halaman *Privacy Policy* publik.

---

## 4. Aset Grafis & Dokumen Store Listing (`docs/store-assets/`)

- [ ] **URL Privacy Policy Publik** (GitHub Pages, Bahasa Indonesia & Inggris, dapat diakses tanpa login).
- [ ] **App Icon Resolusi Tinggi:** `512 x 512 px`, PNG 32-bit (tanpa *alpha* transparan berlebih sesuai pedoman Google).
- [ ] **Feature Graphic:** `1024 x 500 px`, PNG atau JPG (tanpa teks terlalu dekat ke tepi).
- [ ] **Screenshot Perangkat Asli (Minimal 4–6 gambar, rasio 9:16):**
  1. Beranda & Daftar Proyek Presentasi
  2. Editor *Cue Cards* & Target Durasi
  3. Layar Mode Latihan (*Cue Card* + *Waveform Live* + Timer)
  4. Layar Review dengan *Canvas Waveform* dan marker DSP yang benar-benar tersedia/tervalidasi
  5. Transkrip, WPM, atau kandidat filler hanya ditampilkan pada materi listing bila fitur terkait lolos PoC dan benar-benar ada pada build Production; selain itu tampilkan Catatan *Timestamp* Interaktif
  6. Riwayat Sesi & Grafik Tren Progres
- [ ] **Teks Store Listing:** Judul (maks. 30 kar), *Short Description* (maks. 80 kar), *Full Description* (maks. 4.000 kar).
- [ ] **Kuesioner IARC Content Rating & Target Audience:** Umum / Pelajar & Dewasa (jangan mencentang target anak di bawah 13 tahun agar tidak terkena kebijakan *Families Policy* yang jauh lebih ketat).

---

## 5. Alur testing dan publikasi Production

1. Selesaikan pengujian internal di perangkat tim dan unggah build ke *Internal testing* untuk verifikasi instalasi, update, crash, dan alur utama. *Internal testing* merupakan tahap QA yang direkomendasikan; jalur lain yang diwajibkan Play Console tetap harus diikuti.
2. Periksa jenis/tanggal akun Play Console. Bila termasuk kategori akun personal yang diwajibkan, rekrut sedikitnya 12 tester yang tetap *opted-in* tanpa terputus selama 14 hari. Rekrut 15–18 orang sebagai buffer operasional merupakan rekomendasi, bukan minimum formal.
3. Minta tester memasang aplikasi melalui tautan resmi Play Console. Kumpulkan umpan balik dan pantau crash/ANR selama periode testing; simpan bukti tanggal mulai/selesai serta status opt-in.
4. Bila Play Console meminta pengajuan Production access, jawab formulir berdasarkan aktivitas testing dan perbaikan yang benar-benar dilakukan. Jangan mengarang feedback atau aktivitas tester.
5. Setelah persyaratan akun terpenuhi, ajukan release ke Production. Periksa hasil review, selesaikan policy issue bila ada, lalu lakukan rollout.
6. Verifikasi listing aplikasi dapat dibuka di Google Play untuk region sasaran dan install dilakukan dari Play Store. Simpan URL listing, version code/name, tanggal publikasi, screenshot, dan bukti status rollout sebagai evidence.
7. Jika rollout bertahap, pantau Android Vitals, crash/ANR, review pengguna, dan laporkan status rollout. Jangan menyatakan rilis selesai sebelum ketersediaan Production terverifikasi.


## 6. Snapshot kebijakan yang diverifikasi (2 Desember 2026)

- **Target API:** aplikasi baru dan update aplikasi Android biasa harus menargetkan API 36 atau lebih tinggi sejak 31 Agustus 2026.
- **Closed testing:** minimum 12 tester opted-in secara kontinu selama 14 hari berlaku untuk akun developer personal yang dibuat setelah 13 November 2023. Akun VOCA belum diklasifikasikan dalam vault; konfirmasi jenis dan tanggalnya. Setelah syarat terpenuhi, developer mengajukan Production access bila Play Console memintanya. Rekrut 15–18 orang boleh dilakukan sebagai buffer operasional, tetapi itu bukan angka minimum formal.
- **16 KB page size:** dukungan perlu diuji untuk seluruh native library. Halaman resmi Android saat ini menyatakan bahwa mulai 1 Februari 2027 update aplikasi yang tidak mendukung 16 KB page size tidak dapat dirilis di Google Play. Lakukan verifikasi lebih awal karena perangkat Android 15+ dapat memakai page size 16 KB.
- **Privacy Policy:** tetap diwajibkan untuk semua aplikasi, termasuk aplikasi yang tidak mengakses data pribadi/sensitif. URL harus aktif, publik, tidak dibatasi geografi, bukan PDF, dan kebijakan harus tersedia dari dalam aplikasi serta Play Console. Cantumkan identitas developer, kontak, data yang diakses/diproses/dibagikan, penanganan keamanan, retensi, dan penghapusan.
- **Data Safety:** hanya jawab “tidak mengumpulkan” setelah audit aliran data dari kode dan seluruh SDK. Akses/pemrosesan yang hanya terjadi lokal dan tidak dikirim off-device dikecualikan dari definisi collection; transfer ke aplikasi lain di perangkat dan pengiriman oleh library/SDK tetap perlu ditinjau sesuai panduan.

## 7. Bukti publikasi yang wajib disimpan

- [ ] URL listing aplikasi Production di Google Play.
- [ ] Nama versi, `versionCode`, tanggal submit, tanggal approval, dan tanggal mulai rollout.
- [ ] Screenshot status aplikasi di Play Console dan halaman listing publik.
- [ ] SHA-256 AAB yang dipublikasikan dan mapping file R8 untuk versi yang sama.
- [ ] Negara/region dan status rollout (full atau staged).
- [ ] Catatan issue/review Google Play serta perbaikan yang dilakukan.

## 8. Hal yang jangan dikunci sebelum verifikasi

- Harga pendaftaran Play Console dan waktu review tidak menjadi asumsi tenggat tetap; cek pada saat pendaftaran/submission.
- Screenshot 4–6 adalah rekomendasi konten listing, bukan klaim minimum universal. Cocokkan jumlah dan resolusi dengan spesifikasi Play Console saat pengiriman.
- Jangan menentukan target audience “pelajar & dewasa” hanya untuk menghindari Families Policy. Jawab berdasarkan pengguna yang memang ditargetkan produk.
- Jangan menyatakan audio “tidak pernah meninggalkan perangkat” jika crash report, analytics, backup, model hosting, export/share, atau SDK lain dapat mengirim data terkait.
