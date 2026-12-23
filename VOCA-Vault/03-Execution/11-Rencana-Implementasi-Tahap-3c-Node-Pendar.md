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
| kilau, arah, jarak, feed | Kilau, Arah, Jarak | 3 |

Urutan parameter di mesin: `drift`, `width`, `tail`, `bright`, `blend`, `mix`. `width` hanya berpengaruh ke chorus. `blend` semula direncanakan di modul 4, dimajukan ke modul 2 supaya chorus dan reverb bisa dites dan didengar terpisah.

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

## Yang belum diketahui

- Struktur reverb dan pitch shifter Purpl tidak bisa dipastikan dari keluarannya, jadi hasilnya mendekati, bukan sama persis.
- Ada pantulan lemah sekitar -15 dB di dekat 11 ms pada pengukuran chorus. Kemungkinan dari `feed`, diperiksa lagi di modul 3.
