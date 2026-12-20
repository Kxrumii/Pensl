# VOCA 1.0.0

Rilis pertama VOCA: aplikasi Android buat rekam suara, bersihin noise, dan latihan bicara, semuanya jalan di HP. Rilis ke Google Play menyusul. Catatan ini ditandai pre-release sampai versinya live di Play.

## Isi rilis

**Rekam**
- Rekam cepat 48 kHz mono dengan jeda dan lanjut, tetap berjalan saat layar terkunci.
- Rekaman yang terputus (aplikasi tertutup atau HP mati) bisa dipulihkan.
- Peringatan saat mikrofon dibisukan.

**Bersihin suara**
- Noise Reduction dengan lima model yang jalan di HP: GTCRN, DPDFNet, DPDFNet2 48k, DPDFNet8 (bawaan), dan MossFormer2 INT8. Model diunduh sekali lalu dipakai tanpa internet.
- Rantai efek studio: high-pass, expander, EQ 3 band, de-esser, kompresor, normalisasi loudness, dan limiter, dengan preset natural, podcast, dan voiceover. Tersedia juga mode Noise Reduction saja tanpa efek.
- Bandingkan sebelum dan sesudah, lalu ekspor ke WAV atau M4A ke folder pilihan sendiri.
- Pemrosesan rekaman panjang berjalan di latar belakang dengan notifikasi progres dan tombol batal. Hasilnya disimpan sebagai cache dan bisa dihapus dari Settings tanpa menyentuh rekaman.

**Latihan**
- Project dengan beberapa halaman, tiap halaman berisi alat di grid: Timer, Text, PDF, Image, Audio, dan Monitoring. Preset halaman untuk presentasi, voice acting, dan menyanyi.
- Beberapa take per sesi, marker dengan catatan, dan layar Review dengan pemutar serta gelombang suara.
- Riwayat gabungan rekaman dan sesi latihan, dengan pencarian dan filter.

**Tampilan**
- Home tanpa navbar dengan tombol Rekam sebagai aksi utama.
- Tema Studio (gelap) dan Paper (terang), bisa mengikuti sistem.
- Bahasa Indonesia dan English, mengikuti bahasa sistem.
- Logo baru berupa piringan hitam yang dilihat miring seperti lubang hitam.

**Perbaikan di rilis ini**
- Transisi antarlayar memakai fade-through, bukan geser.
- Kartu "belum ada project" tidak lagi sempat muncul sebentar di Practice padahal project sudah ada. Pola yang sama dibereskan di Storage dan Practice Review. Angka hitungan di Home dan daftar di layar Noise Reduction belum disentuh.

## Privasi

- Tanpa akun, tanpa iklan, dan tanpa pengumpulan data. Rekaman, naskah, dan catatan cuma ada di HP, dan cadangan cloud dimatikan.
- Internet hanya dipakai untuk mengunduh model Noise Reduction (opsional). Model diverifikasi SHA-256.
- Izin: mikrofon, notifikasi, dan jaringan. Kebijakan lengkap: [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## Batas yang diketahui

- Hasil Noise Reduction bergantung pada rekaman asli. Suara latar yang sangat keras mungkin tidak hilang sepenuhnya, dan tiap model punya karakter berbeda.
- MossFormer2 membutuhkan RAM 6 GB ke atas.
- Layar dikunci ke portrait di HP. Layout landscape menyusul di v1.1.
- Pengujian fisik baru di satu HP (Infinix, HiOS). Tablet, layar besar, HP merek lain, Themed Icons, dan launcher selain bawaan belum diuji.
- Transisi: kedip data kosong sudah hilang, tetapi di build debug masih ada sekitar satu frame yang lambat tiap pindah layar (ukuran Google: Practice 3,4% ke 3,3%, History 3,0% ke 4,4%, masih di bawah anggaran 5%). Build release dan Baseline Profile belum diukur dan direncanakan di 1.0.1.
- Belum dicek di HP: keadaan nol project, tema Paper pada transisi, dan predictive back secara visual.
- Ekspor ke folder pilihan: di HP uji, dialog pemilih berkas terbuka di akun yang kosong (bukan penyimpanan internal). Folder Download dan penyimpanan internal tetap bisa dipilih lewat menu di dialog. Direncanakan di 1.0.1.
- Timer yang diatur "mulai bersama rekaman" hanya ikut rekaman saat halamannya sedang aktif. Timer di halaman lain tidak ikut. Direncanakan di 1.0.1.

## Memasang

Lewat Google Play setelah versi 1.0.0 live. Rilis ini tidak melampirkan APK.

## Lisensi dan kredit

Hak cipta ada di tim, dan lisensi untuk dipakai ulang belum ditetapkan. Kredit pihak ketiga ada di [README](../README.md#tim-dan-hak-cipta).
