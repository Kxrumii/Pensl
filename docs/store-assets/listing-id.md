# Listing Google Play — Bahasa Indonesia

Batas Play Console: judul 30 karakter, deskripsi singkat 80 karakter, deskripsi lengkap 4.000 karakter. Teks sesuai build 2.0.0 (diperiksa terhadap catatan rilis dan resource, 25 Desember 2026). Panjang: judul 26, deskripsi singkat 77, deskripsi lengkap 2476.

## Judul
Pensl: Editor & Efek Audio

## Deskripsi singkat
Rekam, bersihkan noise, rangkai node efek audio, dan konversi berkas offline.

## Deskripsi lengkap
Pensl (sebelumnya VOCA) adalah editor audio dan rangkaian efek real-time yang berjalan sepenuhnya di HP tanpa internet, tanpa akun, dan tanpa iklan. Seluruh rekaman dan berkas audio diproses langsung di perangkat.

Tiga jalur pakai dalam satu mesin audio real-time:

Rekam & Rapikan Suara
- Rekam 48 kHz mono dengan jeda dan lanjut, tetap berjalan saat layar terkunci
- Pemulihan rekaman yang terputus dan peringatan saat mikrofon dibisukan
- Noise Reduction offline dengan lima model: GTCRN, DPDFNet, DPDFNet2 48k, DPDFNet8, dan MossFormer2
- Mode Ringkas dengan preset siap pakai (Tanpa efek, Natural, Podcast, Voiceover, Pendar, Ruang, Lo-Fi), waveform dengan playhead tengah, pemutaran loop, dan perbandingan A/B (Asli vs Hasil)

Audio Node Editor (Canvas)
- Rangkai dan sambungkan node efek secara bebas di atas mesin audio C++17 real-time (Oboe)
- Node mencakup Gain, Pan, Mix, HPF, EQ 3 & 5 band, Filter, Expander, De-esser, Compressor, Limiter, Saturation, Bitcrusher, Tremolo, Vibrato, Chorus, Flanger, Phaser, Doubler, Stereo Width, Delay, Reverb, Pitch (granular & HQ Signalsmith), dan Shimmer
- Noise Reduction tampil sebagai node nyata setelah Sumber sehingga alur dari mode Ringkas dapat dilihat dan diubah langsung di Canvas
- Preset multi-node Pendar menampilkan jalur paralel Dry, Pitch, Chorus, Shimmer, Mix, Saturation, EQ3, dan Limiter
- Pan, zoom, drag node, pencarian efek dengan ikon, undo/redo, serta mode panel ringkas

Audio Converter (Batch)
- Konversi banyak berkas audio atau video sekaligus ke WAV, FLAC, MP3 (LAME), M4A (AAC), atau Opus
- Pilihan sample rate, kanal (asli/mono/stereo), bitrate, dan metadata tag
- Terima berkas langsung lewat menu Bagikan dari aplikasi lain

Tampilan dan kenyamanan
- Tema Pensil (terang) dan Kapur (gelap), bisa mengikuti sistem
- Grup proyek satu tingkat dan hapus banyak proyek sekaligus (tekan lama)
- Opsi kurangi gerakan (Reduce Motion)
- Bahasa Indonesia dan English

Privasi
- Tanpa akun, tanpa iklan, dan tanpa pelacakan
- Rekaman dan proyek hanya tersimpan di penyimpanan privat aplikasi
- Internet hanya dipakai saat mengunduh model Noise Reduction secara opsional (0,5 sampai 94 MB)

Catatan pembaruan dari VOCA 1.0.0: hanya rekaman mentah yang dibawa ke Pensl 2.0.0; berkas hasil Studio lama dan catatan Review tidak ikut dipindahkan. Aplikasi mendukung arsitektur 64-bit (arm64-v8a dan x86_64). MossFormer2 membutuhkan RAM 6 GB ke atas. Hasil Noise Reduction bergantung pada kualitas rekaman asli.
