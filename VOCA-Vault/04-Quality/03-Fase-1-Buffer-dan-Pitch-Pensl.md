---
title: Fase 1 — Buffer audio dan Pitch granular Pensl
updated: 2026-12-24
tags: [pensl, audio, pengujian]
---

# Fase 1 — Buffer audio dan Pitch granular Pensl

Tindak lanjut [[04-Quality/02-Validasi-Pensl-24-Des]] dan D-084 di [[06-Project-Management/02-Decision-Log]]. Basis 928c974 dengan perubahan lokal. Perangkat Infinix X6871 Android 16 terhubung daya, paket preview terisolasi, sampel bawaan dalam loop, gain akhir −60 dB. Tidak ada perubahan volume sistem.

## Metode

- Satu burst berisi 256 frame pada 48 kHz. Android menerima permintaan ukuran awal. Oboe dapat menyesuaikannya, dan thread kontrol menaikkan satu burst setelah xrun hingga batas empat. Gunakan ukuran aktual di log.
- Latensi di tabel adalah median estimasi stream dari Oboe sesudah pemanasan, bukan pengukuran akustik. Data dikumpulkan tiap 15 detik dan di akhir. CPU memakai selisih waktu CPU seluruh proses dibagi waktu berjalan. 100% setara satu inti. Suhu yang dibaca adalah suhu baterai.
- Beban callback dihitung dari perubahan total waktu render dibagi jumlah callback setelah detik pertama, relatif terhadap durasi satu burst. Periksa jumlah callback per detik terhadap 187,5 sebelum membandingkan perangkat. Blok render pada perangkat lain dapat berbeda dari burst.
- Urutan 2 → 3 → 4 tidak diacak. Satu putaran per kondisi belum cukup untuk membuktikan perbedaan tingkat gangguan. Pengujian durasi pendek tetap terpisah dari syarat 600 detik tiap preset.
- Jalankan pada paket tes dan APK preview yang dibangun bersama. Argumen burst menerima 2, 3 atau 4. stopActivity=true memerlukan foreground=true dan satu preset untuk memeriksa stream terisolasi setelah Activity berhenti.

```sh
adb -s "$SERIAL" shell am instrument -w -e foreground true -e burst 2 -e presets asli -e presetSeconds 185 -e class id.voca.audio.PresetPlaybackTest app.project.kel2.v2test.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$SERIAL" logcat -d -s VocaPresetTest:I
```

## Asli, 185 detik tiap ukuran

| Burst | Frame awal → akhir | Xrun tambahan | Latensi ms | CPU proses | Beban callback | Baterai °C |
|---:|---|---:|---:|---:|---:|---|
| 2 | 512 → 512 | 0 | 21,53 | 3,12% | 0,78% | 36,8 → 36,5 |
| 3 | 768 → 768 | 0 | 27,16 | 3,16% | 0,82% | 36,5 → 36,5 |
| 4 | 1024 → 1024 | 0 | 33,43 | 3,18% | 0,85% | 36,5 → 36,5 |

Ketiganya menghasilkan 187,5 callback per detik dan tidak menambah underrun. Gangguan Asli pada pengujian 600 detik sebelumnya belum terulang di jendela ini.

## Optimasi Pendar

Pitch granular pada mix nol tetap menghitung interpolasi kubik dan jendela kedua butir. Jalur baru meneruskan masukan stereo setelah ramp selesai, sambil mengisi delay, memperbarui rasio dan menggeser fase setiap sampel. Begitu mix mulai naik, proses normal memakai riwayat yang sama. Tidak ada perubahan pada Pitch HQ, graf tersimpan atau parameter preset.

Pada host dengan optimasi Release, lima putaran masing-masing 25.000 blok 1.024 frame untuk Pitch +7 semitone, mix nol, menghasilkan median sekitar 30,15 ns/frame sebelum dan 7,45 ns/frame sesudah. Angka ini hanya untuk satu node pada host. Tes membandingkan kedua kanal dengan jalur penuh, termasuk perubahan rasio, kedua arah ramp mix dan transisi ke 45%.

## Perbandingan di HP, 61 detik per kasus

| Build dan preset | Burst awal diminta | Frame aktual setelah pemanasan | Xrun tambahan | Latensi ms | CPU proses | Beban callback |
|---|---:|---:|---:|---:|---:|---:|
| Sebelum, Pendar | 2 | 512 | 0 | 19,05 | 69,24% | 70,06% |
| Sesudah, Pendar | 2 | 512 | 0 | 17,43 | 56,37% | 56,76% |
| Sesudah, Pendar | 3 | 768 | 0 | 22,07 | 64,02% | 64,74% |
| Sesudah, Pendar | 4 | 1024 | 3 | 31,86 | 66,14% | 66,99% |
| Sesudah, Ruang | 2 | 768 | 0 | 25,07 | 28,01% | 26,93% |
| Sesudah, Ruang | 3 | 768 | 0 | 26,90 | 27,57% | 26,43% |
| Sesudah, Ruang | 4 | 1024 | 0 | 31,56 | 28,57% | 27,34% |

Suhu baterai 36,5 °C pada sampel awal dan akhir di semua putaran 61 detik. Frekuensi render sekitar 187,4–187,5 callback/detik. Tidak ada tambahan underrun dari pembaca sumber. Pada Ruang dengan permintaan dua burst, satu xrun muncul sebelum detik pertama sehingga buffer sudah menjadi 768 frame. Pada Pendar empat burst, waktu render maksimum kumulatif mencapai 50,868 ms saat penghitung xrun bertambah. Empat burst pada laju ini menampung 21,33 ms. Pengukuran tersebut belum memisahkan waktu eksekusi DSP dari waktu thread tertunda.

Perbandingan Pendar dengan dua burst menunjukkan penurunan 13,30 poin persentase pada putaran pendek. Nilai lintas ukuran sangat bervariasi. Jangan menganggap selisih pendek berlaku pada semua HP atau menganggap ukuran buffer sebagai penyebab tunggal.

## Lifecycle dan regresi

Pada emulator Pixel_10a, buka After Rain di Canvas, tekan Play, pastikan kontrol berubah menjadi Pause, matikan layar lalu hidupkan kembali. Ulangi dengan Home dan kembali ke aplikasi. Pada kedua kasus editor tetap pada project yang sama dan kontrol kembali menjadi Play. Ini sesuai penutupan output oleh ProjectScreen ketika ON_STOP. Layar HP fisik tidak dimatikan paksa.

Di HP, pengujian terpisah menjalankan stream native mandiri dan menghentikan Activity. Callback tetap maju selama 21 detik tanpa tambahan xrun atau underrun. Proses tes sempat tertahan setelah stream ditutup sampai Activity dibawa kembali ke depan. Helper tes kemudian diubah untuk memulihkan Activity sebelum menutup stream.

- C++ host Release dan ASan+UBSan serta TSan masing-masing 304 kasus lulus. LeakSanitizer memerlukan pengulangan di luar sandbox. Tes Release dan ASan+UBSan memeriksa ramp dua arah. TSan berjalan pada versi DSP yang sama.
- Build APK debug, APK tes, APK release serta AAR release berhasil. Hasil JVM 472 lulus dan lint debug 0 error dengan 29 peringatan. Instrumentasi emulator 22 lulus dan tes durasi HP dilewati.
- Pengulangan stopActivity selama 21 detik memakai helper akhir lulus dalam 22,857 detik tanpa intervensi. Pemeriksaan alignment 16 KB lulus untuk 8 pustaka AAR dan 22 pustaka APK.

## Pendar 600 detik setelah optimasi

**Belum lolos D-084.** Rata-rata callback setelah pemanasan 63,17%, CPU proses 62,50%, 187,5 callback per detik, suhu baterai 36,5 → 36,4 °C. Median estimasi latensi stream 21,83 ms. Penghitung underrun sumber tetap 256 sejak detik pertama. Penghitung xrun naik dari 0 menjadi 4.

| Interval | Perubahan |
|---|---|
| Detik 346–361 | Dua xrun. Maksimum kumulatif render naik dari 9,58 ke 48,44 ms. Buffer dari 512 ke 768 frame. |
| Detik 526–541 | Dua xrun tambahan. Buffer naik menjadi 1.024 frame. |

Putaran sebelumnya pada [[04-Quality/02-Validasi-Pensl-24-Des]] menghasilkan 69,88% setelah pemanasan tanpa tambahan xrun. Selisih 6,71 poin persentase berasal dari dua putaran terpisah pada perangkat yang sama. Data ini belum mengisolasi penyebab gangguan. Tidak ada bukti bahwa menaikkan buffer awal ke empat burst akan mencegah lonjakan tersebut.

## Rekomendasi

1. Pertahankan dua burst adaptif. Tunda pilihan manual. Memilih angka lebih tinggi menambah latensi pada Asli tanpa manfaat stabilitas yang terbukti dalam putaran ini.
2. Sebelum mengubah kebijakan buffer, ukur waktu CPU thread audio dan waktu dinding pada blok yang sama, serta jeda masuk callback dan jumlah frame aktual. Gunakan agregasi tanpa alokasi di callback dan baca hasilnya dari thread lain. Korelasikan dengan penjadwalan sistem di sekitar xrun. Jika waktu CPU ikut melonjak, profilkan node. Jika hanya waktu dinding yang melonjak, periksa jeda penjadwalan, rute dan kondisi daya.
3. Ulangi pengukuran terkontrol dengan urutan dibalik pada perangkat kedua bila tersedia. Validasi D-084 untuk semua preset pada kandidat akhir dan uji Pendar selama interaksi. Jangan menyatakan audio stabil berdasarkan rata-rata saja.
