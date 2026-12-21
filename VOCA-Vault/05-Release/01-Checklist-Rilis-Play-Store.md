---
title: "Checklist rilis Google Play — VOCA"
type: release-checklist
status: needs-review
updated: 2026-12-21
tags: [voca, playstore, compliance, privacy, release]
---

# Checklist rilis Google Play

Kembali ke [[README|Beranda VOCA]].

Versi ringkas yang ikut repo ada di `docs/PLAYSTORE_CHECKLIST.md`. Dokumen ini lebih lengkap. Centang hanya yang terbukti.

## 1. Target dan akun

VOCA harus tersedia di Google Play **Production** paling lambat **8 Januari 2027** (D-010, D-012). Strategi dan jadwal ada di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]].

- [x] Akun yang diundang bisa mengunggah ke Internal testing dan mengirim rilis Production. Production dikirim 20 Des 2026 dan terlihat tayang 21 Des 2026.
- [ ] Bukti jenis akun dan tanggal pembuatan dari Detail akun. Tidak lagi menghalangi: Production tayang tanpa uji tertutup (D-016, R-20). Dicatat bila pemilik akun memberikannya.
- [x] `applicationId` `app.project.kel2` cocok dengan aplikasi di Console: AAB 1.0.0 diterima dan terpasang dari Play.
- [x] Negara distribusi dan tanggal submit dicatat: 177 negara/wilayah ditambah "tempat lainnya di dunia", dikirim 20 Des 2026 (D-069).

## 2. Kepatuhan teknis

- [x] `compileSdk` 36, `targetSdk` 36, `minSdk` 26.
- [ ] Edge-to-edge: semua layar Compose menangani `WindowInsets`.
- [x] Predictive Back: `enableOnBackInvokedCallback` aktif (sudah di manifest); konfirmasi keluar saat merekam memakai `BackHandler`. Dicoba di emulator API 37.2 (back dari tab non-awal, dari layar awal, dan saat merekam). Belum dicoba di perangkat fisik (#12).
- [ ] **Transisi fade dan layar daftar (D-066):** fade-through untuk semua layar dan tanpa nilai awal palsu di layar daftar. Di HP (build debug): kedip kartu "belum ada project" hilang dan jank versi lama turun separuh, tetapi jank versi Google tidak membaik (Practice 3,4% ke 3,3%, History 3,0% ke 4,4%). Belum dicek: keadaan nol project, tema Paper, bahasa Indonesia, predictive back secara visual, dan build release. Baseline Profile ditunda ke 1.0.1.
- [x] Adaptive icon dengan layer monochrome dan Splash Screen API. Logo final piringan hitam (D-065) menggantikan aset stok: foreground dan monochrome berupa vector drawable dengan layer bernama, latar `#17140F`, splash memakai latar yang sama di mode terang dan gelap. Terlihat benar di HP Infinix (HiOS, launcher dengan mask bawaannya) pada cold start mode sistem terang dan gelap. Belum diperiksa: Themed Icons Android 13+ di launcher stok, mask lingkaran dan squircle di launcher lain, dan splash di Android 12 ke bawah (#93).
- [x] R8 aktif pada build release dan alur inti berjalan di emulator (lihat [[#Catatan verifikasi #13 R8 dan 16 KB]]). Belum: `mapping.txt` disimpan per rilis (#14).
- [x] 16 KB page size pada APK release: `check_sherpa_16kb.sh` (kini memeriksa APK debug dan release) lolos, dan build release jalan di emulator 16 KB. Pemeriksaan pada AAB per ABI ada di catatan #16.
- [x] Ukuran AAB dan unduhan per ABI diukur dengan `bundletool` (lihat [[#Catatan verifikasi #16 ukuran AAB dan kebijakan konten AI]]).
- [x] Backup: semua domain dikecualikan dari cloud backup dan device transfer (D-009). Uji backup dan restore belum dilakukan.

## 3. Izin manifest dan Data Safety

| Izin | Perlu? | Catatan |
|---|---|---|
| `RECORD_AUDIO` | Ya | Inti fitur merekam |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Ya | Menjaga rekaman saat layar mati atau aplikasi berpindah |
| `POST_NOTIFICATIONS` | Opsional | Notifikasi service tetap wajib. Penolakannya tidak boleh memblokir rekaman |
| `INTERNET` | Ya, terbatas | Hanya untuk mengunduh model Noise Reduction. Jelaskan di privacy policy |
| `ACCESS_NETWORK_STATE` | Ya (dari pustaka) | Ditambahkan media3; juga dipakai peringatan unduhan lewat jaringan berbayar (#10) |
| `WAKE_LOCK` | Dari pustaka | Ditambahkan media3 ExoPlayer; aplikasi tidak mengaktifkan wake mode sendiri |
| Storage eksternal, lokasi, kontak | Tidak | Jangan ditambahkan |

Data Safety dijawab setelah audit merged manifest dan seluruh SDK. Data yang diproses lokal dan tidak dikirim ke luar perangkat tidak dihitung sebagai collection, tetapi unduhan model, hosting file model dan SDK tetap harus ditinjau. Jangan menyatakan audio "tidak pernah meninggalkan perangkat" sebelum aliran data diverifikasi (#15).

## 4. Aset listing dan privacy policy

- [x] URL privacy policy publik terpasang di Console dan bisa dibuka (HTTP 200, dicek 20 Des 2026). Dwibahasa (#15). Sumber: `docs/PRIVACY_POLICY.md`. Tautan dari dalam aplikasi belum dicek.
- [x] Ikon 512×512 (`docs/store-assets/icon-512.png`, #93) dan feature graphic 1024×500 (`docs/store-assets/feature-graphic.png`, #112) sudah diunggah. Keduanya dilabeli aset buatan AI di Console karena logo SVG digambar dengan bantuan AI.
- [x] Lima screenshot HP (#112) sudah diunggah. Diambil dari build 1.0.0 di emulator dengan data demo. Waveform dan ringkasan di layar Review memakai data sintetis, dan layar Hasil memakai "Poles saja" tanpa Noise Reduction.
- [x] Judul, deskripsi singkat, dan deskripsi lengkap dalam Indonesia (default) dan English sudah diisi dari `docs/store-assets/listing-id.md` dan `listing-en.md` (#110).
- [x] Kuesioner rating (IARC) dikirim dan target audiens diisi 13 tahun ke atas. Hasil rating dari Google belum dicek.

## 5. Alur rilis

1. Unggah AAB ke track pengujian (Internal testing). Verifikasi instalasi, pembaruan, crash dan alur utama di perangkat yang tersedia.
2. Selesaikan isian Play Console (konten, privasi, Data Safety, rating, audiens, kontak).
3. Submit ke Production. Dikirim sendiri oleh pemilik akses Console pada 20 Des 2026.
4. Periksa hasil review, perbaiki bila ada isu kebijakan, lalu rollout.
5. Pastikan listing bisa dibuka dari akun pengguna umum untuk wilayah sasaran, dan instal dari Play Store.

## 6. Bukti publikasi yang disimpan

- [x] URL listing Production: https://play.google.com/store/apps/details?id=app.project.kel2. Halaman publik bisa dibuka tanpa login (HTTP 200, memuat judul "VOCA: Rekam & Latihan Suara", dicek 21 Des 2026).
- [x] `versionName` 1.0.0, `versionCode` 1, dikirim 20 Des 2026, terlihat tayang 21 Des 2026 (dasbor: rilis terbaru 100%). Jam persetujuan tidak tercatat.
- [ ] Screenshot status di Play Console dan halaman listing publik (belum disimpan di repo).
- [x] SHA-256 AAB dan `mapping` R8 tercatat di bagian "Verifikasi AAB 1.0.0 dan Internal testing". `mapping` ikut tertanam di dalam AAB.
- [x] Wilayah: 177 negara/wilayah ditambah "tempat lainnya di dunia". Rollout 100%.
- [x] Catatan isu review: tidak ada permintaan klarifikasi sampai rilis tayang.

## 7. Snapshot kebijakan (diperiksa 2 dan 17 Desember 2026)

- **Target API:** aplikasi baru dan pembaruan menargetkan API 36 atau lebih sejak 31 Agustus 2026.
- **16 KB page size:** halaman resmi Android menyebut 1 Februari 2027 sebagai batas rilis pembaruan yang tidak mendukungnya.
- **Privacy policy:** wajib untuk semua aplikasi. URL aktif, publik, tidak dibatasi geografi, bukan PDF.
- **Closed testing:** 12 tester × 14 hari hanya untuk akun personal yang dibuat setelah 13 November 2023.

Sumber dan tanggal pemeriksaan ada di [[99-References/01-Referensi-Teknis-dan-Kebijakan]]. Kebijakan berubah; periksa lagi sebelum submit.

## 8. Jangan dikunci sebelum diverifikasi

- Biaya pendaftaran dan lama review.
- Jumlah screenshot yang diminta (cocokkan dengan Console saat submit).
- Klaim privasi absolut ("100% privat", "tidak pernah meninggalkan perangkat").

## Catatan verifikasi #13 R8 dan 16 KB

Dijalankan 18 Des 2026 pada `main` (commit `15a61f2`), build `assembleRelease`, APK universal tanpa tanda tangan.

| Pemeriksaan | Hasil |
|---|---|
| Shrink dan obfuskasi | Satu `classes.dex` 5,0 MB, `mapping.txt` 45 MB, nama kelas dan lambda diobfuskasi; kelas titik masuk (mis. `MainActivity`) tetap |
| Resource shrinking | Berjalan (`resources.txt` terisi), `resources.arsc` 170 KB |
| Ukuran APK universal | 135.645.985 byte (4 ABI: `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`). `libonnxruntime.so` per ABI 15 sampai 26 MB. Ukuran unduhan per ABI diukur di #16 |
| Alignment 16 KB | Semua `.so` di AAR dan di APK debug dan release `0x4000`; `zipalign -c -P 16 4` lulus |
| Jalan di emulator | Pixel_10a, API 37.2, x86_64, `PAGE_SIZE` 16384. APK release ditandatangani dengan keystore sementara di luar repo |

Alur yang dijalankan pada build release di emulator, tanpa crash dan tanpa `ClassNotFound`, `NoSuchMethod`, atau `UnsatisfiedLink`:

- Room: preset bawaan ter-seed dan tampil, sesi rekaman tersimpan dan tampil di Riwayat.
- sherpa-onnx dan ONNX Runtime (JNI): unduh model GTCRN, lalu Studio memproses rekaman dengan hasil "GTCRN aktif (mix 100%, 573 ms)".
- Media3: A/B Player memutar audio hasil Studio.

Batas pengujian:

- Hanya x86_64 di emulator; `arm64-v8a` dan `armeabi-v7a` belum dijalankan.
- Input mikrofon emulator hening, jadi hasil audio (LUFS `-∞`) tidak bisa dinilai kualitasnya. Yang dibuktikan hanya kode tidak rusak oleh R8.
- Belum diuji pada R8: DPDFNet dan MossFormer2, pemutar di layar Review, render PDF dan gambar referensi, ekspor `.m4a`, pembuatan proyek. Aturan keep yang ada (sherpa, onnxruntime, Room, Media3) tampak cukup untuk jalur yang dicoba.
- Unduhan model gagal pada percobaan pertama lalu berhasil pada percobaan kedua tanpa perubahan; penyebabnya belum diketahui (belum ada log yang menjelaskan).
- Perangkat fisik belum dipakai.

## Catatan verifikasi #14 signing, CI, dan manifest

Dijalankan 18 Des 2026 pada branch `issue/14-signing-ci-manifest` (bertumpuk di atas #13).

| Pemeriksaan | Hasil |
|---|---|
| Signing | `app/build.gradle.kts` membaca `keystore.properties` (tidak di-commit; contoh di `keystore.properties.example`). Berkas yang ada tapi tidak lengkap sekarang menghentikan build dengan pesan jelas. `bundleRelease` dengan keystore sementara di luar repo menghasilkan `.aab` 58.496.215 byte yang lolos `jarsigner -verify` |
| Tanpa keystore | `assembleRelease` tetap menghasilkan APK tanpa tanda tangan (dipakai CI) |
| CI | `:dsp:test`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleRelease`, cek 16 KB, dan audit manifest jalan di tiap PR. `mapping.txt`, `usage.txt`, dan `configuration.txt` R8 diunggah sebagai artifact (30 hari) |
| Versi Actions | `checkout` v7, `setup-java` v6, `setup-gradle` v6, `cache` v6 (menggantikan v4 yang memunculkan peringatan Node.js 20), plus `upload-artifact` v7. Hijau atau tidaknya dicek dari run CI PR |
| Izin (merged manifest) | 5 izin dari aplikasi (`RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`, `INTERNET`) ditambah 3 dari pustaka (`ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) |
| Komponen exported | `MainActivity` (launcher) dan `ProfileInstallReceiver` (pustaka, dilindungi izin DUMP). `FileProvider` dan `MicrophoneRecordingService` tidak diekspor; service bertipe `microphone` |

`scripts/check_manifest.sh` gagal bila muncul izin atau komponen eksport di luar daftar, jadi perubahan izin tidak lolos tanpa disengaja. Pengujian negatif (daftar dikurangi dua izin) memang gagal dengan pesan yang jelas.

Cara membuat `.aab` bertanda tangan di mesin pemilik kunci: salin `keystore.properties.example` jadi `keystore.properties`, isi, lalu jalankan `./gradlew :app:bundleRelease`. Hasilnya di `app/build/outputs/bundle/release/`.

Batas: kunci rilis yang sebenarnya belum ada di mesin ini, jadi penandatanganan hanya diuji dengan keystore sementara. Kunci rilis perlu dibuat dan disimpan aman oleh pemilik akun, dan bila memakai Play App Signing, kunci unggah yang didaftarkan ke Play Console.

## Catatan verifikasi #16 ukuran AAB dan kebijakan konten AI

Dijalankan 18 Des 2026 pada branch `issue/16-aab-kesiapan-play` (bertumpuk di atas #14), `bundleRelease` ditandatangani keystore sementara.

| Pemeriksaan | Hasil |
|---|---|
| Ukuran `.aab` | 58.496.215 byte (batas ukuran basis Play 200 MB) |
| Perkiraan unduhan per ABI (`bundletool` 1.18.3, `get-size total`) | `arm64-v8a` 15.056.646 byte, `armeabi-v7a` 14.020.392, `x86_64` 16.556.038, `x86` 16.768.766. Jauh di bawah APK universal 135,6 MB karena Play hanya mengirim ABI perangkat |
| 16 KB pada AAB | 28 berkas `.so` di `base/lib/*` semuanya lolos; tiga split APK arm64 lolos `zipalign -c -P 16 4` |
| Cara mengulang | `BUNDLETOOL_JAR=/jalur/bundletool.jar ./scripts/measure_aab_size.sh` |

Kebijakan konten AI Google Play (diperiksa 18 Des 2026 lewat pencarian; teks kebijakan terbaru tetap perlu dibaca langsung di Policy Center sebelum submit): kebijakan itu mengatur aplikasi yang **menghasilkan** konten dari prompt teks, suara, atau gambar (chatbot, text-to-image, atau suara dan video orang nyata buatan AI), dan mewajibkan fitur pelaporan konten di dalam aplikasi. Noise Reduction VOCA membersihkan rekaman milik pengguna sendiri secara lokal, tidak menerima prompt, dan tidak membuat konten baru, jadi kemungkinan besar di luar cakupan. Deskripsi listing sebaiknya menyebutnya "Noise Reduction" (bukan "AI") sesuai D-047 dan tidak menjanjikan kemampuan generatif.

Sumber: [Understanding Google Play's AI-Generated Content policy](https://support.google.com/googleplay/android-developer/answer/14094294).

Belum bisa diperiksa dari sini dan tetap terbuka: izin akun di Play Console (unggah dan rilis ke track pengujian dan Production), bukti jenis dan tanggal pembuatan akun, serta unggahan build ke track pengujian (butuh izin eksplisit dan akun yang punya akses).


## Catatan verifikasi #15 (privacy policy, jawaban Play Console, listing)

- Privacy policy ditulis ulang dan dibuat dwibahasa (formal), memakai istilah Noise Reduction, menyebut GitHub Releases sebagai sumber unduhan (setelah mirror di #10), dan menambah `ACCESS_NETWORK_STATE` dan `WAKE_LOCK`. Catatan internal di bagian atas dokumen dihapus karena dokumen ini publik.
- Audit dependensi runtime (`:app:dependencies`, `releaseRuntimeClasspath`): AndroidX, Compose, Room, Media3, Kotlin, `:dsp`, dan `sherpa-onnx.aar` lokal. Tidak ada Firebase, Play Services, SDK iklan, atau analytics. Jadi Data Safety bisa dijawab "tidak mengumpulkan" selama unduhan model tetap satu-satunya akses jaringan.
- Draf jawaban Data Safety, App Content, dan deklarasi foreground service ada di `docs/PLAY_CONSOLE_ANSWERS.md`. Draf listing ada di `docs/store-assets/listing-id.md` dan `listing-en.md` (judul 27 dan 29 karakter, deskripsi singkat 73 dan 76, deskripsi lengkap sekitar 1.100). Isinya hanya fitur yang ada di `main`.
- **Belum selesai dan tidak bisa dari sini:** URL publik (GitHub Pages baru diaktifkan setelah PR ini di-merge supaya versi lama tidak terbit), tautan privacy policy di dalam aplikasi, aset grafis (ikon 512, feature graphic 1024×500, screenshot), video demonstrasi foreground service, email kontak developer, dan pengisian di Play Console.

## Verifikasi AAB 1.0.0 dan Internal testing (20 Desember 2026)

AAB dibuat pemilik akun dari `main` (commit `411fc09`) dengan keystore rilis, lalu diukur dari sini. Nilai di bawah hasil perintah, bukan perkiraan.

| Pemeriksaan | Hasil |
|---|---|
| Berkas | `app/release/app-release.aab`, 60.012.711 byte |
| SHA-256 AAB | `44a54f691368b65966b8b765c0fceb67ea3e92b7bfaf5de839540f4b14c649c2` |
| `mapping` R8 | Sudah ikut di dalam AAB (`BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map`, 52.394.312 byte), jadi tidak perlu diunggah terpisah. SHA-256 `7f817b00aa1560b83a5d547bdf8d8d747a161c92fd0ded99b7aa8acdd25cf6f5` |
| `bundletool validate` | Lolos (exit 0) |
| Tanda tangan | `jarsigner -verify`: jar verified. Sertifikat unggah RSA 2048 / SHA256withRSA, berlaku 19 Des 2026 sampai 13 Des 2051 |
| Manifest | `versionCode` 1, `versionName` 1.0.0, `minSdk` 26, `targetSdk` dan `compileSdk` 36, tanpa `debuggable` dan `testOnly`, `allowBackup="false"`, portrait |
| Izin | `RECORD_AUDIO`, `FOREGROUND_SERVICE` (+ `MICROPHONE`, `MEDIA_PROCESSING`, `DATA_SYNC`), `WAKE_LOCK`, `POST_NOTIFICATIONS`, `INTERNET`, `ACCESS_NETWORK_STATE` |
| Perkiraan unduhan `arm64-v8a` | 16.127.820 byte (`get-size total`). Play Console menampilkan ukuran pasang 16,2 MB |
| 16 KB | `zipalign -c -P 16 4` lolos pada split `arm64` dan master. Tujuh berkas `.so` arm64 punya alignment segmen LOAD `0x4000` |
| Play App Signing | Aktif ("Ditingkatkan") |
| Peringatan Console | Simbol debug native tidak ada. Tidak ada kode native milik sendiri, jadi aman diabaikan |

### Hasil uji dari instalasi Play (satu HP: Infinix, Android 16)

Dipasang dari Play setelah build debug dicopot (data terhapus, jadi ini fresh install).

- Dicoba lewat adb dan langsung di HP oleh pemilik akun, hasilnya aman: izin mikrofon (tolak dua kali lalu pulih lewat Settings), izin notifikasi (penolakan tidak memblokir rekam), rekam dengan jeda dan lanjut, layar mati 10 detik tetap merekam, simpan, putar, unduh model, Noise Reduction di latar belakang, bandingkan Original dan Enhanced, ekspor M4A, project latihan dengan marker dan Review, Timer, PDF, Audio, bahasa Indonesia, tema Studio dan Paper, ikon launcher.
- Temuan: dialog simpan terbuka di akun cloud yang kosong (#101) dan Timer "mulai bersama rekaman" hanya ikut halaman yang aktif (#102). Keduanya tidak menghalangi rilis dan masuk 1.0.1.
- Tipe foreground service pemrosesan Studio terbaca `0x1` di `dumpsys` meski manifest dan kode menyatakan `0x2001`. Layanan tetap berjalan sebagai foreground. Penyebabnya sudah terbukti (20 Des): `ServiceCompat.startForeground` di `androidx.core` memotong bit `mediaProcessing`, jadi di Android 15 ke atas sistem hanya mencatat `dataSync`. Dicoba di emulator Android 17 (tiga cara panggil), konsisten dengan HP Android 16. Android 15 dan perbaikan di HP belum diuji. Perbaikan dijadwalkan di 1.0.1 (#104), deklarasi Play Console tetap mengikuti manifest.
- **Belum diuji:** HP selain Infinix, Android 15 dan 16 di emulator (emulator yang ada Android 17), tablet dan layar besar, WAV hasil ekspor di build Play, skenario gangguan (panggilan masuk, penyimpanan penuh, proses dimatikan sistem), serta pengukuran hasil tiap model Noise Reduction di build Play. Lewat adb hanya DPDFNet8 yang dijalankan. Pemilik akun menyatakan menu model aman, tanpa angka.
- Production, formulir App content, Data safety, deklarasi foreground service, dan listing belum diajukan atau diisi saat uji ini dibuat. Semuanya diisi dan dikirim sesudahnya (lihat bagian di bawah).

## Pengajuan Production 1.0.0 (20 Desember 2026)

Dibaca dari halaman Ringkasan publikasi di Play Console setelah pengajuan. Isian dibuat dari `docs/PLAY_CONSOLE_ANSWERS.md` dan dikirim sendiri oleh pemilik akses Console.

| Item | Yang terkirim |
|---|---|
| Rilis Production | 1 (1.0.0), "Memulai peluncuran penuh". AAB sama dengan yang diuji di Internal testing |
| Negara | 177 negara/wilayah ditambah "tempat lainnya di dunia" (D-069) |
| Listing | Indonesia (default) dan English, judul "VOCA: Rekam & Latihan Suara" |
| Aset | Ikon dan feature graphic berlabel aset buatan AI. Lima screenshot tidak dilabeli |
| Konten aplikasi | Rating konten (kuesioner baru), target audiens 13 tahun ke atas, URL kebijakan privasi, pernyataan iklan (tanpa iklan), Data safety, pernyataan aplikasi kesehatan, akses aplikasi (semua fungsi tersedia tanpa akses khusus) |
| Kategori | Aplikasi Musik & Audio |
| Foreground service | Tiga tipe dideklarasikan: `dataSync`, `mediaProcessing`, `microphone`. Video demo YouTube berstatus Unlisted: satu untuk mikrofon, satu untuk pemrosesan di latar belakang |
| Publikasi | Publikasi terkelola nonaktif, jadi tayang otomatis setelah disetujui |

Belum diketahui atau belum selesai:

- Hasil rollout: unduhan, ulasan, dan Android vitals belum terisi (dasbor menampilkan "Data belum tersedia").
- Status pedagang (trader) belum dideklarasikan. Banner di Console menunggu pemilik akun (R-19).
- Jenis dan tanggal akun tetap belum terbukti, tetapi Production tayang tanpa uji tertutup, jadi R-20 tidak terjadi untuk rilis ini.
- Tipe foreground service pemrosesan Studio terbaca `0x1` di HP karena `ServiceCompat` memotong `mediaProcessing`. Deklarasi di Console tetap tiga tipe sesuai manifest. Perbaikannya di 1.0.1 (#104).

## Status tayang (21 Desember 2026)

- Dasbor Play Console: rilis produksi terbaru 100%, tidak ada perubahan yang belum dipublikasikan, ringkasan perlindungan "baik".
- Halaman publik listing bisa dibuka tanpa login: https://play.google.com/store/apps/details?id=app.project.kel2.
- Akun tester Internal testing masih melihat label beta internal dan listing tidak muncul di pencarian. Penyebab yang paling masuk akal: build Production dan Internal testing sama-sama versionCode 1, sehingga Play tetap melayani akun tester dari track pengujian, dan aplikasi baru butuh waktu masuk indeks pencarian. Belum dibuktikan lewat akun non-tester. Versi 1.0.1 dengan versionCode lebih tinggi akan menyelesaikannya.
- Belum ada data unduhan, ulasan, atau Android vitals.
