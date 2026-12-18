---
title: "Canvas, halaman dan preset"
type: interaction-design
status: needs-review
updated: 2026-12-18
tags: [voca, redesign, canvas, presets]
---

# Canvas, halaman dan preset

[[01-Product/03-Redesign-Ruang-Latihan|Peta redesign]] · [[06-Project-Management/02-Decision-Log|Decision Log]]

## Layout untuk HP

**D-020 dan D-021.** Grid menjadi layout pertama. Setiap halaman mengikuti ruang layar yang tersedia. Satu project bisa memiliki beberapa halaman. Saat satu halaman penuh, pengguna dapat menambah halaman tanpa memperkecil naskah sampai sulit dibaca.

| Alternatif | Nilai untuk pengguna | Batas dan keputusan |
|---|---|---|
| Grid seperti widget Android | Drag dan resize dengan posisi yang rapi | Ukuran mengikuti sel. Dipilih untuk v1 |
| Split | Membagi ruang secara horizontal atau vertikal dengan divider | Efisien untuk beberapa panel, susunan kompleks lebih sulit diubah. Kandidat lanjutan |
| Freeform seperti PureRef | Pan, zoom, layer, overlap, grouping dan lock per alat | Alat bisa keluar layar dan gesture bisa bertabrakan. Kandidat lanjutan |
| Adaptive | Grid dan panel menyesuaikan ruang di sekitarnya | Perubahan otomatis perlu mudah diprediksi. Masih terbuka sebagai mode keempat atau peningkatan Grid dan Split |

Canvas dengan ukuran dokumen tetap mudah dibatasi, tetapi rasio HP berbeda-beda. Satu layar saja membatasi alat yang bisa ditambahkan. Scroll vertikal bisa berbenturan dengan guliran naskah. Multipage menjaga tiap susunan tetap terlihat utuh dengan konsekuensi pengguna perlu berpindah halaman.

### Usulan penempatan dan resize

- Gunakan grid internal yang mengikuti ruang efektif layar. Kandidat 12 kolom dalam portrait memberi pembagian setengah, sepertiga dan seperempat. Uji jumlah kolom, tinggi baris, landscape, ukuran font dan orientasi sebelum menetapkan angka.
- Alat pertama memakai ukuran yang sesuai. Untuk alat berikutnya, tawarkan area kosong, tampilkan pratinjau saat diseret dan gunakan snapping. Hindari overlap di Grid. Saat ruang habis, tawarkan halaman baru atau penataan ulang.
- Alat punya ukuran minimum. Timer ringkas cukup menampilkan angka. Versi lebih besar bisa menampilkan tombol, progres dan target. Audio Player dapat berkembang dari play/pause menjadi seek bar, volume dan waveform. Pertahankan area sentuh yang mudah dijangkau.
- Pertimbangkan Undo/Redo, panel yang dapat diciutkan dan Focus Mode untuk memperbesar satu alat sementara. Saat kembali, pulihkan layout. Status rekaman dan timer penting sebaiknya tetap terlihat.
- Untuk mode tambahan, pertimbangkan menyimpan susunan terpisah per layout dengan tool yang sama. Mode tetap per project lebih sederhana tetapi membatasi perpindahan. Konversi berulang berisiko menghilangkan susunan lama. Aturan pergantian layout belum diputuskan.

## Interaksi dan halaman

**D-026 · Hybrid.** Alat dapat langsung digunakan. Pengguna bisa mengunci layout tanpa masuk Practice Mode. Dua mode yang sepenuhnya terpisah menambah langkah saat hanya perlu stopwatch. Interaksi yang selalu bisa mengedit berisiko menggeser materi saat latihan.

| Interaksi yang diusulkan | Canvas biasa | Layout Lock | Practice Mode |
|---|---|---|---|
| Gunakan alat, navigasi halaman, rekam | Ya | Ya | Ya |
| Edit konfigurasi | Ya | Ya | Kontrol yang perlu saat latihan |
| Tambah, hapus, resize, pindah, ganti preset | Ya | Terkunci | Terkunci |
| Toolbar editor | Terlihat | Terlihat | Disembunyikan |

Ketuk untuk menggunakan alat. Tekan lama untuk memilih, lalu geser melalui handle atau ubah ukuran dari tepi. Ketuk area kosong untuk membatalkan seleksi. Sediakan menu alternatif untuk tindakan yang biasanya memerlukan gesture. Pinch di dalam PDF atau gambar mengubah tampilan konten. Edit Mode di sini berarti keadaan saat menata canvas biasa.

Di Practice Mode, sembunyikan grid dan handle, jaga layar menyala selama latihan di foreground, serta sediakan kontrol rekam dan navigasi ringkas. Saat keluar, pulihkan status lock sebelumnya. Memperbesar satu tool melalui Focus Mode juga tidak mengubah status [[01-Product/05-Sesi-Rekaman-dan-Studio|sesi atau rekaman]].

### Pengelolaan halaman yang diusulkan

- Saat mengedit, tampilkan deretan thumbnail yang dapat disembunyikan dan Page Overview untuk menambah, menamai, mengurutkan, menduplikasi dan menghapus halaman.
- Saat berlatih, sediakan tombol sebelumnya/berikutnya, indikator dan daftar halaman. Batasi swipe horizontal ke area navigasi agar tidak merebut gesture alat. Bedakan indikator **Canvas 2/4** dan **PDF 15/32**.
- Duplikat biasa membuat alat independen. Duplikat tertaut membuat tampilan lain dari alat yang sama. Pilihan per alat dapat menyusul. Lihat [[02-Architecture/05-Tool-Tampilan-dan-Sinkronisasi|aturan penautan]].
- Halaman juga bisa mewakili urutan latihan seperti pemanasan, membaca lirik, mengulang chorus, rekam dan evaluasi. Perpindahan otomatis antarhalaman masih berupa ide.

## Preset dari Home dan canvas

**D-024 dan D-025.** Di Home, memilih preset membuat project. Di canvas, mengetuk preset menerapkannya langsung pada halaman aktif. Halaman kosong dapat langsung diisi. Pada halaman berisi alat, gunakan **Smart Replace** secara default dan sediakan **Apply as New** untuk memulai dari awal di halaman yang sama.

| Pilihan | Hasil | Status |
|---|---|---|
| Smart Replace | Gunakan kembali alat yang cocok, sesuaikan penempatan dan tambahkan yang kurang | Default disepakati |
| Apply as New | Gunakan instans baru beserta nilai awal preset | Alternatif disepakati |
| New Page | Terapkan di halaman baru dan pertahankan halaman aktif | Usulan |
| Merge | Tambah alat ke susunan lama | Lanjutan karena konflik ruang perlu ditangani |

**Contoh.** Halaman sudah memuat timer 15 menit, PDF UAS dan audio meter. Preset Presentation memuat timer 10 menit, PDF kosong dan Notes. Smart Replace mempertahankan 15 menit serta file UAS, menambah Notes, mengikuti layout preset dan melepas tampilan meter dari halaman. Apply as New memakai timer 10 menit dan PDF kosong.

Usulan pengaman saat mengganti preset adalah mempertahankan tautan alat yang cocok, menyimpan alat yang dilepas di project dan menyediakan Undo. Jika ada dua timer yang sama-sama cocok, tawarkan pemilihan. Mengganti satu halaman tidak boleh mengatur ulang timer di halaman lain. Masih perlu diputuskan cara menangani konflik dengan alat yang disematkan.

### Jenis preset yang dibahas

| Tingkat | Isi | Prioritas usulan |
|---|---|---|
| Tool | Konfigurasi satu alat seperti timer 10 menit | Lanjutan |
| Page | Susunan dan pengaturan alat satu halaman | Fokus v1 |
| Project | Beberapa halaman dan relasi Linked Tool | Lanjutan |

Sediakan preset bawaan dan buatan pengguna. Contohnya Quick Practice, Presentation, Public Speaking, Singing, Voice Acting, Dubbing dan Podcast sesuai ketersediaan alat. Usulan menu mencakup detail, simpan susunan sebagai preset, duplikat, edit dan hapus preset pribadi. Default penyimpanan yang diusulkan hanya menyertakan layout dan konfigurasi. Penyertaan materi pribadi perlu pilihan eksplisit. Berbagi preset, Master Layout dan impor preset masih terbuka.
