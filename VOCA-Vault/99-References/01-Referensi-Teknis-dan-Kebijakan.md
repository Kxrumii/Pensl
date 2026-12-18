---
title: "Referensi Teknis dan Kebijakan VOCA"
type: references
status: maintained
checked: 2026-12-02
tags: [voca, references, android, google-play]
---

# Referensi Teknis dan Kebijakan

Kembali ke [[README|Beranda VOCA]].

Tanggal pemeriksaan snapshot: **2 Desember 2026** (kebijakan Google) dan **17 Desember 2026** (izin dan waktu review Play Console). Persyaratan Play Console, Android, dan versi library dapat berubah; periksa kembali saat implementasi/release.

## Android platform

| Topik | Sumber | Catatan untuk VOCA |
|---|---|---|
| API 36 minimum AGP | [Android Gradle Plugin — compatibility](https://developer.android.com/build/releases/about-agp) | API 36 memerlukan minimal AGP 8.9.1. Tetap kunci Gradle/JDK/Kotlin dan dependency plugin lain dalam satu matriks. |
| Versi AGP/Gradle | [AGP release and compatibility](https://developer.android.com/build/releases/about-agp) | Contoh: AGP 8.9 memerlukan Gradle 8.11.1. Jangan hanya menaikkan AGP tanpa memeriksa wrapper. |
| Microphone Foreground Service | [Foreground service types required](https://developer.android.com/about/versions/14/changes/fgs-types-required) | Tipe `microphone`, deklarasi permission, dan `RECORD_AUDIO` wajib dipenuhi sesuai API. |
| FGS background start | [Restrictions on starting FGS from background](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) | Microphone FGS tidak dapat dimulai dari background pada kasus umum; mulai dari layar aplikasi yang terlihat. |
| Notification permission | [Notification runtime permission](https://developer.android.com/develop/ui/compose/notifications/notification-permission) | `POST_NOTIFICATIONS` bukan prasyarat memulai FGS. Saat ditolak, notifikasi FGS masih terlihat di Task Manager, bukan notification drawer. |
| 16 KB page size | [Support 16 KB page sizes](https://developer.android.com/guide/practices/page-sizes) | Uji seluruh native `.so`, packaging alignment, dan runtime pada lingkungan 16 KB. Halaman resmi menyebut 1 Februari 2027 untuk batas release update yang tidak mendukung. |
| Auto Backup | [Back up user data with Auto Backup](https://developer.android.com/identity/data/autobackup) | Default backup memasukkan hampir semua app data; cloud backup dan device transfer dapat diberi aturan berbeda. Perhatikan database Room (project, sesi, catatan). |

## Google Play

| Topik | Sumber | Catatan untuk VOCA |
|---|---|---|
| Target API | [Target API level requirements](https://support.google.com/googleplay/android-developer/answer/11926878) | Sejak 31 Agustus 2026, aplikasi baru/update Android biasa menargetkan API 36+. |
| Closed testing | [Testing requirements for new personal developer accounts](https://support.google.com/googleplay/android-developer/answer/14151465) | Akun personal yang dibuat setelah 13 November 2023 harus punya 12 tester opted-in secara kontinu minimal 14 hari sebelum akses Production. |
| Data Safety | [Provide information for Data Safety](https://support.google.com/googleplay/android-developer/answer/10787469) | Collection berarti data dikirim off-device; akses/pemrosesan yang hanya lokal dan tidak dikirim off-device tidak perlu dinyatakan sebagai collection. SDK tetap perlu diaudit. |
| Privacy Policy | [Developer Program Policy](https://support.google.com/googleplay/android-developer/answer/18265346) | Semua aplikasi harus menyediakan privacy policy yang publik, aktif, dan tersedia melalui aplikasi dan Play Console. |
| Asset Delivery | [Play Asset Delivery](https://developer.android.com/guide/playcore/asset-delivery) | Google Play mengirimkan asset pack sesuai mode delivery; uji ukuran, offline behavior, dan hasil merged manifest. PAD tidak menggantikan audit permission atau seluruh SDK. |

## sherpa-onnx / Noise Reduction

| Topik | Sumber | Catatan untuk VOCA |
|---|---|---|
| Android offline | [sherpa-onnx Android docs](https://k2-fsa.github.io/sherpa/onnx/android/index.html) | Pemrosesan berjalan lokal; integrasi diuji pada perangkat sasaran |
| Rilis | [sherpa-onnx releases](https://github.com/k2-fsa/sherpa-onnx/releases) | Versi yang dipakai: 2.0.3. Ukuran AAR bukan ukuran akhir APK/AAB dan tidak membuktikan kompatibilitas 16 KB |
| Riwayat isu 16 KB | [Issue #2413](https://github.com/k2-fsa/sherpa-onnx/issues/2413), [Issue #3291](https://github.com/k2-fsa/sherpa-onnx/issues/3291) | Periksa dependency native yang benar-benar ikut dibundel. Jangan simpulkan dari satu library |
| Model | Katalog di `AiModelCatalog.kt` (GTCRN, DPDFNet, MossFormer2) | Lisensi tiap model dan runtime diverifikasi di LICENSE repo asal (#10) |

## Catatan sumber

- Tidak ada benchmark kompetitor yang terdokumentasi. Jangan membuat klaim tentang produk lain tanpa sumber primer dan tanggal pemeriksaan.
- Semua hasil benchmark teknis mencatat tanggal, perangkat, versi Android, versi library, checksum model, konfigurasi dan berkas hasil.
