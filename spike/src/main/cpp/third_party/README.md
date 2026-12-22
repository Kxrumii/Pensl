# Pustaka pihak ketiga (spike)

Disalin apa adanya (header-only, lisensi MIT) untuk uji kualitas dan beban pitch shifter. Belum diputuskan dipakai di produk; keputusan akhir dicatat di Decision Log.

| Pustaka | Sumber | Versi | Lisensi |
|---|---|---|---|
| Signalsmith Stretch | https://github.com/Signalsmith-Audio/signalsmith-stretch | commit 88061fd (22 Okt 2026) | MIT, lihat `signalsmith-stretch/LICENSE.txt` |
| Signalsmith Linear | https://github.com/Signalsmith-Audio/linear | tag 0.6.6, commit 7bb1c8f | MIT, lihat `signalsmith-linear/LICENSE.txt` |

Signalsmith Stretch memakai Signalsmith Linear untuk FFT. Jalur FFT bawaan dipakai (tanpa PFFFT, IPP, atau Accelerate).
