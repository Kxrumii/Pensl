# Pustaka pihak ketiga (spike)

Disalin apa adanya (header-only, lisensi MIT) dan dipakai node pitch HQ serta shimmer di `:engine` (D-077).

| Pustaka | Sumber | Versi | Lisensi |
|---|---|---|---|
| Signalsmith Stretch | https://github.com/Signalsmith-Audio/signalsmith-stretch | commit 88061fd (22 Okt 2026) | MIT, lihat `signalsmith-stretch/LICENSE.txt` |
| Signalsmith Linear | https://github.com/Signalsmith-Audio/linear | tag 0.6.6, commit 7bb1c8f | MIT, lihat `signalsmith-linear/LICENSE.txt` |

Signalsmith Stretch memakai Signalsmith Linear untuk FFT. Jalur FFT bawaan dipakai (tanpa PFFFT, IPP, atau Accelerate).
