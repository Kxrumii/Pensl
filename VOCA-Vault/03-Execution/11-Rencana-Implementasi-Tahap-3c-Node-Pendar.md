# Rencana Tahap 3c: Node Pendar

Node gabungan chorus dan shimmer reverb. Nama tampilan **Pendar** (Indonesia) dan **Glow** (Inggris), keterangan kecil "Chorus + Shimmer Reverb", id di mesin `pendar`. Nama sudah disetujui 23 Desember 2026.

Target perilakunya berasal dari pembedahan Purpl di [[02-Architecture/09-Riset-Referensi-Sistem-Serupa]]. Kode dan biner Purpl tidak dibongkar, dan nama kontrolnya tidak dipakai. Node chorus, reverb, dan shimmer yang umum tetap ada.

## Susunan

```mermaid
flowchart LR
  in([masukan]) --> chorus
  in --> s((+))
  chorus --> s
  s --> reverb
  reverb --> pitch --> gerbang --> s
  reverb -- feed --> chorus
  chorus --> campur[imbang]
  reverb --> campur
  campur --> mix --> out([keluaran])
```

Gerbang shimmer membaca masukan asli, bukan keluaran chorus.

## Kontrol

| Parameter | Tampilan | Modul |
|---|---|---|
| `drift` | Goyang | 1 |
| `width` | Lebar | 1 |
| `mix` | Campur | 1 |
| `tail` | Ekor (1 sampai 20 s) | 2 |
| `bright` | Terang | 2 |
| `blend` | Imbang (0 chorus saja, 0,5 keduanya, 1 reverb saja) | 2 |
| `shimmer` | Kilau (bawaan 0,88) | 3 |
| `direction` | Arah (naik, turun, keduanya) | 3 |
| `interval` | Jarak (5, 7, atau 12 semitone) | 3 |
| `feed` | Feed (reverb kembali ke chorus) | 3 |

Urutan parameter di mesin: `drift`, `width`, `tail`, `bright`, `blend`, `mix`, `shimmer`, `direction`, `interval`, `feed`. `width` hanya berpengaruh ke chorus. `blend` semula direncanakan di modul 4, dimajukan ke modul 2 supaya chorus dan reverb bisa dites dan didengar terpisah.

## Urutan modul

Tiap modul diukur terhadap Purpl pada sinyal uji yang sama, lalu didengar dan disetujui sebelum lanjut.

1. **Chorus.** Tiga suara per kanal dengan telat tengah 13,0, 15,8, dan 17,4 ms, laju 0,45, 0,40, dan 0,385 Hz, dan fase kanan berbeda dari kiri. Ayunan 0 sampai 5,5 ms mengikuti `drift` (1,7 ms pada 0,45). Suara ketiga lebih pelan. Wet dibatasi high-pass 120 Hz orde empat dan low-pass 7,5 kHz orde dua.
2. **Reverb.** Bunyi pertama sekitar 7 ms lalu naik bertahap sampai 150 ms, RT60 frekuensi tinggi lebih pendek, masukan dari sinyal asli dan chorus, dengan modulasi.
3. **Shimmer dan feed.** Level oktaf setara nada dasar dan stabil di ekor, gerbang pada nada yang ditahan sekitar 0,3 s, kilau tersebar di sekitar oktaf pas.
4. **Preset dan beban.** Preset Kilau Senja diganti menjadi Sumber, Pendar, Keluaran. Pendar dihitung sebagai node berat. Beban diukur di HP.

## Hasil modul 2

Reverbnya `dsp/pendar_reverb.h`: HP satu kutub 100 Hz dan peredam kecil di 310 dan 900 Hz, empat allpass, pantulan awal enam tap pada 7 sampai 101 ms, lalu FDN 8 jalur yang mulai terisi sesudah 100 ms. Modulasi jalur memakai interpolasi Lagrange enam titik. Level tidak dikompensasi terhadap panjang ekor.

Sesudah dengar pertama, reverb Pendar terasa lebih kasar dan ramai dari Purpl di bagian instrumen. Dua penyebabnya:

- Interpolasi allpass melompat tiap kali telat melewati batas sampel dan menambah desis lebar. Pada nada 3000 Hz, energi di atas 4000 Hz tercatat -61 dB (Purpl -69 dB), sekarang -86 dB.
- Rentang 100 sampai 1500 Hz 2 sampai 3 dB lebih keras.

| Ukuran (Ekor 8 s, Terang 0,7) | Purpl | Pendar |
|---|---|---|
| Bunyi pertama | 7,2 ms | 7,0 ms |
| RT60 500 Hz sampai 4 kHz | 7,3 sampai 7,9 s | 7,2 sampai 8,0 s |
| RT60 8 sampai 16 kHz | 5,1 s | 5,1 s |
| Lebar garis ekor nada 3 kHz | 9 sampai 13 Hz | 8 sampai 14 Hz |
| Chorus + reverb, instrumen uji, terhadap masukan | +4,0 dB | +4,7 dB |
| Chorus + reverb, nyanyian uji, terhadap masukan | +5,0 dB | +4,4 dB |

Lolos tes host (285, juga dengan sanitizer), tes unit Kotlin, build release `:engine`, dan lint. Belum diuji di HP. Versi sesudah perbaikan belum didengar.

## Hasil modul 3

Shimmer ada di `dsp/pendar_shimmer.h`: keluaran reverb digeser oleh dua suara granular per arah (jendela 95 ms, selisih setelan 1,0055 dan 0,9965 sehingga berdenyut sekitar 8 Hz), diredam di frekuensi tinggi, lalu dikembalikan ke masukan reverb. Gerbangnya membaca suara asli: terbuka sesudah nada ditahan 370 ms dan menutup dalam 200 ms. Feed mengalirkan reverb kembali ke chorus.

| Ukuran (bawaan, feed 0) | Purpl | Pendar |
|---|---|---|
| Oktaf terhadap nada 440 Hz saat ditahan | sekitar -3 dB | sekitar -3 dB |
| Oktaf kedua (1760 Hz) | -8 sampai -11 dB | -5 sampai -7 dB |
| Nada 0,15 s | tanpa oktaf | tanpa oktaf |
| Oktaf mulai terdengar | 0,4 sampai 0,6 s | 0,5 sampai 0,8 s |
| RT60 500 Hz sampai 1 kHz dengan feed penuh | 9,6 s | 9,4 s |
| Penuh, nyanyian uji, terhadap Purpl | | -0,2 dB |
| Penuh, instrumen uji, terhadap Purpl | | +2,4 dB |
| Penuh, nada panjang uji, terhadap Purpl | | -1,6 dB |

Lolos tes host (291, juga dengan sanitizer), tes unit Kotlin, build release `:engine`, dan lint. Sudah didengar dan disetujui. Belum diuji di HP. Beban di laptop sekitar 1,7 kali shimmer HQ lama, dioptimalkan dan diukur di HP pada modul 4.

## Hasil modul 4

- Preset bawaan **Pendar** (sumber, Pendar, limiter, keluaran) ada di `CreativePresets.pendar()` dan `scripts/graf/pendar.txt`. Susunan Kilau Senja dihapus. Limiter dipertahankan untuk menahan puncak sinyal wet.
- Pendar dihitung node berat bersama `PITCH_HQ` dan `SHIMMER`, paling banyak dua per graf (`TOO_MANY_HEAVY_NODES`).

Tes perangkat `:engine` di Infinix X6871 (23 Desember 2026, satu kali jalan): 19 dari 20 lulus. Gate beban preset Pendar gagal.

| Skenario di callback (anggaran 5,33 ms) | Rata-rata | Dari anggaran | Xrun |
|---|---|---|---|
| Node Pendar sendirian | 2,89 ms | 54% | 0 |
| Preset Pendar (Pendar + limiter), gate 50% | 2,84 ms | 53% | 0 |
| Dua Pendar dua arah | 4,49 ms | 84% | 1 (di detik pertama) |
| Graf kreatif Tahap 3, sebagai pembanding | 3,24 ms | 61% (pernah 49 sampai 55%) | 0 |

Render preset yang sama di luar callback (76 s audio, program arm64 di `/data/local/tmp`, clock penuh):

| Inti | Waktu | Setara per callback |
|---|---|---|
| Menengah 3,0 GHz | 2,42 s | sekitar 3% anggaran |
| Kecil 2,0 GHz | 11,5 s | sekitar 15% anggaran |

Jadi angka di callback sebagian besar ditentukan clock CPU yang rendah saat beban dianggap ringan, sama seperti temuan spike.

Penghematan yang sudah dicoba di HP:

| Perubahan | Inti kecil | Suara |
|---|---|---|
| Baca garis tunda bersebelahan (sempat masuk, lalu dikembalikan) | 0% | identik |
| LTO, atau `-fno-math-errno` | 1% | identik |
| Perkalian sebagai ganti pembagian di Lagrange | 4% | beda di bit terakhir |
| Tiga perubahan di atas sekaligus | 6% | beda di bit terakhir |
| Baca kubik di reverb | 6% | berubah, ekor tinggi lebih pendek |

Gate diganti (D-084): 10 menit tanpa xrun sesudah detik pertama, rata-rata di bawah 70% anggaran. Uji ulang preset Pendar di HP yang sama **lolos**: rata-rata 1,65 ms atau 31% anggaran selama 10 menit, puncak 5,04 ms, xrun 0. Rata-rata per menit di tiga menit terakhir naik pelan dari sekitar 33% ke 36%, suhu baterai 32,8 ke 35,2 °C. Layar menyala, speaker, pengisi daya tersambung.

Angka 31% pada uji panjang dan 53% pada uji 10 detik berasal dari kode yang sama, jadi rata-rata di callback berubah banyak antarsesi. Uji dengan baterai, mode hemat daya, panas tinggi, atau HP yang lebih lemah belum ada.

## Review akhir

Review independen atas seluruh perubahan Tahap 3c menemukan tiga masalah di jalur yang tidak disentuh tes. Ketiganya diperbaiki dengan tes yang gagal dulu.

| Temuan | Perbaikan |
|---|---|
| Arah "keduanya" berosilasi sendiri selama gerbang terbuka. Derau ruangan -41 dB tumbuh jadi dengung sekitar -12 dB | Penguatan dua arah diturunkan: dikali 0,55 untuk interval 12 semitone dan 0,38 untuk 5 dan 7. Di 81 kombinasi interval, tail, dan bright, hasilnya paling tinggi 0,5 dB di atas render tanpa shimmer |
| Nada lama berbunyi lagi sesudah arah dipindah bolak-balik, sampai -12,6 dBFS | Penggeser nada yang baru dipakai lagi dibersihkan dulu |
| Ekor bisa dilaporkan 60 detik, dan setelan bawaan menambah sekitar 10 detik hening saat ekspor | Ekor dibatasi 20 detik dan rumusnya `1 + tail × (1,2 + 0,2 × shimmer) + 6 × feed × min(1, tail / 4)`. Bawaan 20,8 s jadi 15,1 s, dan sinyal sudah di bawah -70 dB di akhir ekor |

Suara arah "keduanya" berubah (shimmer lebih pelan) dan perlu didengar ulang. Arah naik dan turun tidak berubah.

Ditunda: satu sampel NaN atau Inf mematikan node sampai di-reset. Node Reverb, Shimmer, Delay, dan EQ lima band juga begitu, jadi ini batas lama mesin.

## Sesudah didengar

Arah "keduanya" hasil review terdengar lebih kecil shimmernya daripada sebelumnya. Pengukuran ulang untuk mengembalikan kerasnya juga menemukan dengung yang masih tersisa: di tail sekitar 4 detik dengan `drift` 0, derau ruangan membengkak sampai 24 dB, termasuk di arah naik. Tes sebelumnya hanya memakai tail 1, 8, dan 20 detik dengan `drift` bawaan, jadi lolos.

| Temuan | Perbaikan |
|---|---|
| Jalur `feed` paling kuat di tail 4 detik, dan dengan chorus diam resonansinya menumpuk | Batas penguat `feed` terhadap tail diturunkan dari 2,0 menjadi 1,5. Hanya terasa di tail di bawah sekitar 5,3 detik |
| Shimmer dua arah terlalu pelan | Yang menentukan dengung adalah hasil kali penguatan naik dan turun, jadi jalur naik dikembalikan dan jalur turun yang dikecilkan. Oktaf: naik 0,8, turun 0,1 (mengecil lagi di tail di atas 12 detik). Kuart dan kuint: naik 0,55, turun 0,08 |

Arah "keduanya" di setelan bawaan sekarang dalam 1 dB dari versi sebelum review di semua pita (sebelumnya sampai 8 dB lebih pelan di atas 8 kHz). Konsekuensinya oktaf bawah di arah ini lebih pelan daripada sebelumnya.

Sapuan di semua arah, interval, dan 14 panjang tail (dengan `drift`, `bright`, dan `feed` divariasikan) tidak menemukan level yang tumbuh lebih dari 2 dB. Kasus yang paling mepet dirender dua menit: naik-turun sekitar 2 dB tanpa arah. Preset bawaan (arah naik, tail 8 detik) identik dengan acuan.

**Uji di HP** (Infinix X6871, 23 Desember 2026, satu kali jalan sesudah semua perbaikan review dan perbaikan di atas): 20 tes perangkat `:engine` lulus. Preset Pendar 10 detik rata-rata 2,65 ms atau 50% anggaran, puncak 4,82 ms, xrun 0, di bawah gate 70%. Graf kreatif Tahap 3 memakan 55% (Signalsmith) dan 61% (granular). Dua node berat terburuk (dua Pendar atau dua shimmer Signalsmith dua arah) memakan 80% dengan 1 xrun. Uji panjang 10 menit tidak diulang.

## Yang belum diketahui

- Struktur reverb dan pitch shifter Purpl tidak bisa dipastikan dari keluarannya, jadi hasilnya mendekati, bukan sama persis.
- Ada pantulan lemah sekitar -15 dB di dekat 11 ms pada pengukuran chorus. Kemungkinan dari `feed`, diperiksa lagi di modul 3.
