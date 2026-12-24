---
title: "Rencana stabilisasi Pensl V2 menuju kandidat rilis"
type: plan
status: in-progress
updated: 2026-12-24
tags: [voca, pensl, v2, stabilisasi, pengujian, rilis]
---

# Rencana stabilisasi Pensl V2 menuju kandidat rilis

[[06-Project-Management/04-Audit-Pensl-V2-24-Des|Audit dan langkah reproduksi]] · [[03-Execution/06-Roadmap-V2|Roadmap]] · [[03-Execution/15-Desain-UX-Fase-2|Desain UX]] · [[06-Project-Management/02-Decision-Log|Decision Log]]

> [!note] Status pelaksanaan (24 Desember 2026 — kandidat `053c75b`)
> Gelombang stabilisasi 1 (`b27b996`, paket 4.1–4.4 untuk `A1`–`A5` dan `B1`–`B5`), gelombang 2 (`9426e8f`, paket 4.5–4.6), serta perombakan visual **Pensl** (`3ab51fb`, `053c75b`) sudah diterapkan. Verifikasi otomatis pada `053c75b` lulus seluruhnya: Gradle release/debug/test/lint (`468/468` tes JVM, 0 error, 29 warning), `check_manifest.sh`, `check_sherpa_16kb.sh`, `check_engine_16kb.sh` (`8/8` AAR & `22/22` APK `0x4000`), dan `17/19` tes instrumentasi `Pixel_10a` (2 dilewati lewat `assumeTrue`). C++ ASan+UBSan dan TSan lulus pada `9426e8f` tanpa perubahan di `engine/` sesudahnya. Item yang masih `[ ]` membutuhkan HP fisik, evaluasi dengar, atau persiapan listing Play Store.

**Tujuan.** Pengguna bisa merekam atau mengimpor audio, mencoba Pendar atau preset bicara, mengubah satu kontrol, membandingkan, menutup, membuka ulang dan mengekspor hasil yang sama. Pengguna berpengalaman bisa mengubah cabang di Canvas atau Daftar tanpa kehilangan revisi yang masih bisa didengar.

**Arsitektur.** Pertahankan satu `ProjectDocument` untuk Ringkas, Canvas dan Daftar. Pisahkan revisi valid, draf dan percobaan preset. Sumber, status NR, visualisasi, pemutaran dan snapshot ekspor harus bisa ditelusuri ke revisi yang sama. Pertahankan graf DAG dan lokasi NR di awal aliran audio.

**Teknologi.** Kotlin, Compose, Room 5, coroutines, JNI, C++17, Oboe, MediaCodec, LAME dan backend NR yang sudah tersedia. Acuan awal `f2bd305`. Semua kotak di bawah adalah pekerjaan mendatang.

## Urutan dan keputusan

Prioritaskan fase 4 pada roadmap. Merombak Beranda atau menambah keluarga efek sekarang akan memperbesar jumlah alur yang harus diuji ulang, sedangkan dua masalah yang sudah terbukti menyangkut akses project dan durasi hasil. Mulai dengan satu perjalanan editor yang dapat direproduksi. Kerjakan pemulihan data dan konsistensi audio sebelum penyempurnaan visual. Pengujian performa akhir memakai kandidat yang sudah memuat semua perubahan suara.

| Prioritas | Paket | Ketergantungan | Hasil untuk pengguna |
|---|---|---|---|
| P1 | 4.1 Tes perjalanan | Langsung | Perjalanan utama teruji sesuai UI saat ini |
| P1 | 4.2 Pemulihan dokumen dan NR | Fixture 4.1 | Akses sumber dan pekerjaan lama tetap tersedia |
| P1 | 4.3 Konsistensi audio | Revisi valid 4.2 | Durasi, A/B dan ekspor dapat dipercaya |
| P1–P2 | 4.4 Layar adaptif dan Daftar | Tes 4.1, kontrak NR 4.2 | Kontrol penting terjangkau pada HP dan tablet |
| P2 | 4.5 Karakter Pendar | 4.3 | Kontribusi setiap cabang dapat dijelaskan |
| Syarat kandidat | 4.6 Uji terpadu dan peninjauan | 4.1–4.5 | Satu paket yang bisa diuji ulang secara konsisten |
| Menjelang rilis | 5 Persiapan update | 4.6 dan persetujuan pemilik | Update V1 yang dapat dipertanggungjawabkan |

**Pilihan produk yang perlu dibedakan dari implementasi.** Pakai Pensl dan aturan masuk desain 15 sebagai acuan audit sesuai D-090 dan D-091. Diskusi awal memilih VOCA sementara dan Canvas sebagai pembuka. Sebelum mengunci materi rilis, konfirmasi identitas dan alur masuk dengan pemilik. Pertahankan contoh langsung ke Canvas Pendar supaya pengalaman modular tetap mudah ditemukan. Uji alternatif Canvas untuk impor pertama bila pengguna kesulitan menemukan editor. Rekam tetap membuka Ringkas selama evaluasi.

## 4.1 Perbaiki bukti pengujian perjalanan editor

- [x] Reproduksi A5 pada paket terpisah dengan `app/src/androidTest/java/id/voca/audio/EditorJourneyTest.kt`. Catat kegagalan baris 41 sebelum mengubah tes. Gunakan resource ID, semantics aksi dan status terpilih yang nyata. Jangan mengandalkan koordinat, teks Inggris tetap atau penambahan timeout. (Terverifikasi `OK (1 test)` pada `b27b996` / `9426e8f`.)
- [ ] Pisahkan tiga skenario. Beranda kosong → contoh → Canvas Pendar. Impor pertama → Ringkas → pilih Pendar → Canvas. Buka project lama → mode yang disimpan → menu Daftar → buat ulang Activity → kembali ke Canvas.
- [ ] Lanjutkan perjalanan sampai mengubah Shimmer, A/B, undo/redo, coba preset lalu batal, tutup dan buka ulang. Periksa dokumen tersimpan dan nilai parameter. Tambahkan uji ekspor ke tujuan sintetis dan decode hasilnya. Tombol aktif saja belum membuktikan isi file.
- [ ] Jalankan jalur singkat ini pada emulator di CI untuk menangkap perubahan navigasi. Pisahkan tes berdurasi panjang ke pekerjaan perangkat khusus. Laporkan tes tanpa argumen durasi sebagai dilewati.

**Lulus bila** skenario bekerja pada data kosong dan data berisi project lain, tes hanya membersihkan fixture yang dibuat sendiri, serta kegagalan benar-benar terdeteksi bila preset atau riwayat hilang.

## 4.2 Selamatkan akses dokumen dan pulihkan NR

Lokasi utama di `app/src/main/java/id/voca/audio/`. Mulai dari tes gagal di `ProjectDocumentTest`, `ProjectViewModelTest`, `ExportPlannerTest` dan `VocaMigrationTest`.

- [x] **A1.** Buat fixture dokumen dari `7eb6ae0` yang memakai ID 35, termasuk variasi dengan parameter kustom, draf dan preset pengguna. Tambahkan versi tak dikenal serta audio yang benar-benar hilang sebagai pembanding. Uji buka, ekspor, dan pemuatan preset lewat decoder yang sama.
- [x] Pisahkan versi format graf dari versi Room di `core/project/ProjectDocument.kt`. Tawarkan dengar atau salin sumber, simpan dokumen lama utuh dan buat project baru berdasarkan Pendar terkini atas pilihan eksplisit pengguna. Jangan mengganti suara atau membuang parameter lama secara diam-diam. Jika tersedia pemetaan yang teruji, tampilkan batasnya sebelum migrasi.
- [x] **B1.** Sediakan pemulihan NR bersama di `ProjectScreen.kt` untuk Ringkas, Canvas dan Daftar. Tampilkan model yang dibutuhkan, dengar Asli, unduh, coba lagi, pilih model lain atau matikan. Saat kembali dari Pengaturan, periksa model tersimpan beserta checksum. Batal mempertahankan pilihan lama.
- [x] **B2.** Di `ProjectViewModel.kt`, turunkan kolom aktif Room dari revisi yang benar-benar terdengar. Uji putus kabel → tambah, bypass, ganti atau matikan NR → hentikan proses → buka ulang → pulihkan atau sambungkan → undo/redo. Bandingkan sumber PCM, model, wet mix, attenuation, bypass dan revisi.
- [x] **B3.** Buat satu aturan aksi kabel untuk `EditorWorkspace.kt`, `GraphCanvas.kt` dan `GraphList.kt`. Sisipkan efek di sisi keluaran NR dengan target jelas atau nonaktifkan aksi pada kabel terkunci. Hapus NR harus eksplisit. Uji dari tap, drag, menu dan aksi aksesibilitas.
- [ ] Jalankan kembali migrasi 1/2/3/4 → 5 dengan dua take memakai berkas sama, judul kosong, model tidak dikenal, WAV hilang dan proses mati saat pembersihan. Pastikan inventaris sesuai D-086, persetujuan pembersihan berlaku pada inventaris yang ditinjau dan project duplikat tetap dapat dibuka.

**Lulus bila** tidak ada kehilangan sumber atau dokumen saat pemulihan gagal, tidak ada pesan audio rusak untuk format yang tak didukung, dan semua mode dapat keluar dari kondisi model hilang. Ekspor draf tidak lengkap tetap diblokir dengan alasan dan jalan pemulihan.

## 4.3 Samakan representasi audio dengan hasil ekspor

- [x] **A2.** Tambahkan tes dengan waktu virtual untuk `finishGesture`, input angka, reset, bypass, undo/redo dan pergantian sumber. Reproduksi After Rain → Pendar → Shimmer → Decay 8 s menjadi 0,5 s. Bandingkan durasi sesudah debounce, setelah buka ulang dan jumlah frame WAV. Angka 23 dan 10 detik adalah bukti reproduksi, bukan konstanta hasil baru.
- [x] Satukan pemicu waveform setelah perubahan audio diterima. Batalkan pekerjaan lama dan cocokkan aset, identitas NR serta revisi graf sebelum memasang hasil. Bila render gagal atau audio di atas tiga menit, buang visualisasi lama dan tampilkan fallback sumber yang benar. Geser kartu dan zoom tidak memicu render.
- [ ] Uji seek saat jeda, Loop saat berganti sumber, A/B di tengah dan di ekor, kehilangan fokus, cabut headphone, putar ulang dan rotasi saat putar. Periksa satu gesture menghasilkan satu langkah undo.
- [ ] Bekukan revisi saat pemilih file dibuka. Ubah preset saat pemilih aktif dan pulihkan setelah proses dimatikan. Bandingkan render pra-master dari revisi tersebut. Uji WAV, FLAC, AAC, MP3 dan Opus sesuai encoder tersedia. Pisahkan perbedaan mastering dan kompresi lossy dari kesalahan pemilihan graf.

**Lulus bila** durasi dan waveform diperbarui tanpa membuka ulang, tidak ada hasil render usang menimpa revisi baru, dan file tujuan memuat revisi yang dipilih.

## 4.4 Pastikan tugas utama terjangkau di setiap ukuran

- [x] **A3.** Di `SimpleProjectWorkspace.kt`, uji kontrol putar yang selalu terlihat dengan waveform lebih pendek. Bandingkan dengan dua kolom untuk ruang lebar ketika tinggi cukup. Pilih berdasarkan akses Play, A/B, NR dan Ekspor tanpa harus menggulir bolak-balik.
- [x] **A4.** Di `GraphLayout.kt` dan `GraphCanvas.kt`, pertahankan Lihat Semua sebagai ikhtisar. Bandingkan susunan jalur paralel terpisah dengan fokus otomatis ke cabang terpilih. Pastikan label penuh, slot dan tujuan kabel dapat dibaca saat fokus. Jangan memindahkan kartu yang telah diatur manual.
- [x] **B4.** Pisahkan izin playback dari izin edit. Uji jeda → ciutkan pemutar → coba preset → putar → batal/terapkan. Ulangi dengan panel terbuka, keyboard aktif dan mode Daftar. Pastikan tombol Kembali menutup lapisan teratas tanpa menghilangkan racikan.
- [x] **B5.** Beri label dan nilai aksesibel pada switch NR, slider kekuatan dan campuran. Verifikasi target sentuh 48 dp, urutan fokus mengikuti aliran, dan fokus setelah hapus kembali ke tetangga. Uji sambungan paralel dan Mix sepenuhnya lewat Daftar.
- [ ] Ulangi matriks HP 1080×2424 dan 2016×952, tablet 2000×3200 dan 3200×2000, serta split-screen. Periksa 479/480 dp tinggi dan 639/640 dp lebar setelah insets. Sertakan font 1×/2×, ID/EN, terang/gelap, panel, keyboard, dua cabang dan Studio panjang. Periksa juga Beranda, Rekam, Share, Converter, Pengaturan dan lembar ekspor.

**Lulus bila** kontrol putar dan ekspor dapat ditemukan pada tampilan awal, pratinjau selalu bisa didengar dan dibatalkan, rotasi mempertahankan pekerjaan, serta Daftar menyediakan tugas yang sama tanpa gesture Canvas. Dukungan engsel khusus tetap ditunda.

## 4.5 Nilai Pendar sebagai preset dan bahan belajar

- [x] Bekukan render baseline dari `engine/src/main/kotlin/id/voca/engine/CreativePresets.kt` dan `scripts/graf/pendar.txt`. Tambahkan tes kontribusi per cabang di samping tes topologi (`pendar_preset_branch_contributions_and_mono_safety`). Catat gain, latensi, ekor, clipping, korelasi stereo dan hasil mono.
- [ ] Bandingkan A, setelan netral saat ini, dengan B, harmoni atau saturasi ringan. Ubah satu parameter per eksperimen dan samakan loudness untuk uji dengar. Gunakan sumber berizin berupa ucapan, vokal tahan dan instrumen. Periksa oktaf bawah serta arah gabungan.
- [ ] Jika A lebih jelas, tandai kontrol netral sebagai pilihan eksplorasi. Jika B dipilih, perbarui preset baru dan pertahankan graf project lama. Demokan lewat satu alur Asli → Pendar → perubahan Shimmer → A/B → ekspor, mengikuti pelajaran penyajian dari Purpl.

**Lulus bila** tim bisa menjelaskan kontribusi tiap cabang, pilihan awal didukung hasil render dan uji dengar menjelang rilis, serta kandidat terpilih lolos D-084.

## 4.6 Uji terpadu pada satu kandidat

- [ ] Catat hash commit, varian, ABI, versi OS, model perangkat, kondisi daya, suhu, rute audio dan jumlah frame per burst. Pisahkan hasil preview, release teroptimasi, emulator dan perangkat fisik. Ulangi pemeriksaan yang terdampak setiap kali kandidat berubah.
- [x] Jalankan unit test, lint, C++ host reguler, ASan/UBSan dan TSan sesuai `.github/workflows/android-ci.yml`. Tinjau setiap peringatan lint baru terhadap baseline 53 (turun menjadi 29 warning, 0 error pada `053c75b`). Periksa manifest, ABI dan alignment 16 KB. Pastikan seluruh suite yang diharapkan benar-benar berjalan. (ASan+UBSan & TSan lulus pada `9426e8f`; tidak ada perubahan di `engine/` sesudahnya.)
- [ ] Jalankan D-084 untuk semua tujuh preset di HP. Per preset, ukur 600 detik, nol xrun tambahan setelah detik pertama, underrun tidak bertambah dan rata-rata callback di bawah 70% anggaran. Verifikasi callback terus maju. Ulangi Pendar ketika pan, zoom, geser kenop dan ganti graf. Uji perangkat lebih lemah bila tersedia.
- [ ] Ukur dua Shimmer HQ dua arah, Pitch HQ bersama Shimmer, dua cabang wet Pendar dan pergantian graf berat saat crossfade. Pertahankan batas dua node berat sampai bukti mendukung perubahan. Bila terjadi gangguan, tunjukkan node penyebab dan opsi bypass tanpa mengganti kualitas ekspor otomatis.
- [ ] Uji Rekam → Ringkas → NR → ekspor, impor video dengan persetujuan salinan penuh, Share kedua saat aktivitas berlangsung, batch melebihi 100 berkas, izin URI hilang, konflik nama, penyimpanan penuh dan proses mati saat menyalin. Pastikan pemulihan tidak menghapus tujuan lama atau cache aktif.
- [ ] Uji kelima model saat unduhan dibatalkan, checksum berbeda, jaringan hilang, model dihapus dan default berubah. Bedakan izin unduh dari kemampuan memproses lokal. Dokumentasikan perilaku untuk stereo yang diringkas menjadi mono.
- [ ] Review perubahan sejak audit, termasuk staged, unstaged, file baru dan hasil tes. Periksa pemakaian `:spike` dan FileProvider sebelum menghapusnya. Pertahankan `:dsp` selama masih menjadi dependensi aplikasi atau tes paritas.

### Perintah acuan

Dari root checkout, jalankan build lokal dengan paket debug terpisah. Periksa ID APK sebelum instalasi. Perintah pertama menghasilkan APK release lokal untuk audit manifest dan pustaka native.

```bash
./gradlew --offline -PisolatedTest :app:assembleDebug :app:assembleDebugAndroidTest \
  :app:testDebugUnitTest :engine:testDebugUnitTest :dsp:test :app:lintDebug \
  :app:assembleRelease :engine:assembleRelease
./scripts/check_manifest.sh
./scripts/check_sherpa_16kb.sh
./scripts/check_engine_16kb.sh engine/build/outputs/aar/engine-release.aar
./scripts/check_engine_16kb.sh app/build/outputs/apk/release/app-release-unsigned.apk
```

Setelah APK aplikasi dan tes terisolasi dari kandidat yang sama terpasang di perangkat uji yang dipilih, gunakan serial perangkat secara eksplisit. Perintah kedua khusus HP fisik. Tujuh preset membutuhkan sekitar 70 menit, di luar waktu persiapan.

```bash
adb -s "$SERIAL" shell am instrument -w -e foreground true \
  app.project.kel2.v2test.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$SERIAL" shell am instrument -w -e foreground true \
  -e class id.voca.audio.PresetPlaybackTest -e presetSeconds 600 \
  app.project.kel2.v2test.test/androidx.test.runner.AndroidJUnitRunner
```

**Tahan kandidat** jika ada sumber hilang, draf merusak revisi valid, model mengunci project, ekspor salah revisi, audio putus berulang, kegagalan sanitizer, atau tugas utama tidak dapat diselesaikan dengan aksesibilitas. Catat hasil yang belum diuji secara terpisah dari hasil lulus.

## 5 Persiapan update dan uji manual menjelang rilis

- [x] Sinkronkan [[00-Home/01-Status-Proyek]], [[03-Execution/06-Roadmap-V2]], [[03-Execution/14-Rencana-Induk-V2-Canvas-dan-Rilis]], [[06-Project-Management/02-Decision-Log]], dan [[README]] (24 Desember 2026). Pembaruan spesifikasi, risiko, checklist rilis, README publik, catatan rilis, privasi, dan listing dilakukan menjelang rilis.
- [ ] Bandingkan izin, trafik aktual, data yang dipertahankan dan fitur latihan yang hilang dengan penjelasan pengguna. Periksa lisensi dan sumber LAME, Oboe, Signalsmith, sherpa-onnx, ONNX Runtime, model, font, maskot dan sampel. Verifikasi lima tautan unduhan model.
- [ ] Siapkan update V1 dengan data sintetis dan signing uji yang cocok di lingkungan terisolasi. Verifikasi rekaman, take, judul, pilihan efek, inventaris lama dan dampak dukungan 64-bit. Cocokkan kode versi tertinggi dan signing dengan Play Console kampus tanpa menyalin credential.
- [ ] Jadwalkan uji manual pemilik hanya menjelang rilis. Minta pemula merekam, membersihkan dan mengekspor tanpa penjelasan node. Minta pengguna berpengalaman mengubah cabang, menyimpan preset, lalu memakainya pada audio lain. Catat waktu ke hasil pertama, salah ketuk, kebutuhan bantuan dan keberhasilan kembali ke Asli. Sertakan uji dengar Pendar dan TalkBack.
- [ ] Setelah persetujuan eksplisit untuk track terkait, verifikasi update nyata dan instalasi bersih. Keputusan produksi terpisah. Siapkan pemantauan crash/ANR dan langkah penghentian perluasan distribusi. Siapkan perbaikan yang bisa membuka skema terbaru.

**Batas fase.** Belum ada persetujuan publikasi dalam dokumen ini. Repo turunan, migrasi ke akun pribadi, subgraf/makro, feedback antar-node dan dukungan engsel khusus tetap di luar paket stabilisasi.

Rujukan tambahan tersedia di [[04-Quality/01-Checklist-Pengujian-UAT-dan-Edge-Case]], [[05-Release/01-Checklist-Rilis-Play-Store]] dan [[06-Project-Management/03-Risk-Register]].
