# Pustaka pihak ketiga (spike)

Disalin apa adanya (header-only, lisensi MIT) dan dipakai node pitch HQ serta shimmer di `:engine` (D-077).

| Pustaka | Sumber | Versi | Lisensi |
|---|---|---|---|
| Signalsmith Stretch | https://github.com/Signalsmith-Audio/signalsmith-stretch | commit 88061fd (22 Okt 2026) | MIT, lihat `signalsmith-stretch/LICENSE.txt` |
| Signalsmith Linear | https://github.com/Signalsmith-Audio/linear | tag 0.6.6, commit 7bb1c8f | MIT, lihat `signalsmith-linear/LICENSE.txt` |

Signalsmith Stretch memakai Signalsmith Linear untuk FFT. Jalur FFT bawaan dipakai (tanpa PFFFT, IPP, atau Accelerate).

## LAME (D-087)

| Pustaka | Sumber | Versi | Lisensi |
|---|---|---|---|
| LAME (libmp3lame) | https://downloads.sourceforge.net/project/lame/lame/3.100/lame-3.100.tar.gz (situs proyek: https://lame.sourceforge.io) | 3.100 | LGPL 2.0 atau lebih baru, lihat `lame/COPYING` dan `lame/LICENSE` |

Arsip asli: 1.524.133 byte, SHA-256 `ddfe36cab873794038ae2c1210557ad34857a4b6bdc515785d1da9e175b1da1e`. Yang disalin hanya `libmp3lame/*.{c,h}`, `libmp3lame/vector/lame_intrin.h`, `include/lame.h`, `COPYING`, `LICENSE`, dan `README`, tanpa perubahan. Berkas tambahan satu-satunya adalah `lame/config.h`, pengganti keluaran `configure`.

LAME dibangun sebagai `libmp3lame.so` terpisah dan ditaut secara dinamis, jadi bisa diganti dengan versi yang dibangun ulang: ubah sumbernya di folder ini lalu bangun aplikasi.
