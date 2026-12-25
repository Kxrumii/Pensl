# Logo VOCA

Logo berupa piringan hitam yang dilihat miring seperti lubang hitam: cincin cahaya di belakang, cakram beralur di depan, dan titik merah sebagai tombol rekam. Berkas SVG di direktori ini merupakan arsip logo VOCA 1.0, sedangkan `pensl-mark-pencil.png` dan `pensl-mark-chalk.png` adalah mark Pensl 2.0.

| Berkas | Isi |
| --- | --- |
| `voca-icon-studio.svg` | Ikon penuh dengan latar `#17140F`, sumber `icon-512.png` |
| `voca-mark-studio.svg` | Logo tanpa latar, warna tema Studio (amber `#F5A524`, merah `#FF5A4F`) |
| `voca-mark-paper.svg` | Logo tanpa latar, warna tema Paper (teal `#1F5F5B`, merah bata `#AE3A19`) |
| `voca-mark-mono.svg` | Satu warna, untuk ikon monokrom dan cetak |

Tiap bentuk punya grup bernama (`cincin_cahaya`, `cakram`, `titik_rekam`) supaya mudah diubah. Kanvas 216 unit setara 108 dp, dan seluruh bentuk berada di dalam zona aman 66 dp.

Ikon launcher di aplikasi ada di `app/src/main/res/drawable/ic_launcher_foreground.xml` dan `ic_launcher_monochrome.xml`. Ikon 512 dirender ulang dengan `rsvg-convert -w 512 -h 512 voca-icon-studio.svg`, lalu diubah ke RGBA 32-bit.
