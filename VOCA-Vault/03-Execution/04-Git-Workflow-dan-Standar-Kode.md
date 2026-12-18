---
title: "Git Workflow & Standar Kode — VOCA"
tags: [voca, git, github, pull-request, conventions]
status: accepted
---

# Git Workflow & Standar Kode Tim

Kembali ke [[README|Beranda VOCA]].

`main` adalah satu-satunya branch integrasi, pekerjaan dilacak melalui GitHub Issues, dan setiap issue dikerjakan pada branch tersendiri (D-017). Tidak ada branch `develop`.

## 1. Aturan inti

1. **Satu GitHub Issue = satu branch kerja = satu Pull Request.**
2. Semua branch kerja dibuat dari `main` terbaru.
3. Setiap PR menargetkan **langsung ke `main`**.
4. Perubahan masuk ke `main` hanya melalui PR yang sudah direview dan seluruh required CI checks lulus.
5. Gunakan **Squash and Merge** untuk menggabungkan PR.
6. Setelah merge, tutup issue melalui `Closes #<github-issue-number>` pada deskripsi PR dan hapus branch kerja.
7. Jangan menggunakan `develop`, release branch permanen, atau branch yang menampung beberapa issue.

Jika suatu pekerjaan terlalu besar untuk diselesaikan secara mandiri dalam satu PR, pecah menjadi beberapa GitHub Issue yang masing-masing memiliki acceptance criteria, branch, dan PR sendiri. Pastikan dependensi issue dibuat eksplisit. Jika beberapa anggota harus berkolaborasi pada satu issue, gunakan satu branch issue yang sama dan tetapkan satu pemilik PR; jangan membuat branch/PR tambahan untuk issue yang sama.

## 2. Penamaan branch

Gunakan nomor GitHub Issue aktual:

```text
issue/<github-issue-number>-<short-description>
```

Contoh:

```text
issue/7-ketahanan-rekaman
issue/9-dua-bahasa
issue/19-sinkronisasi-vault
```

Nomor issue GitHub adalah satu-satunya acuan backlog. Tidak ada ID internal lain.

## 3. Alur kerja satu issue

```bash
# 1. Pastikan working tree bersih dan main terbaru
git status --short
git switch main
git pull --ff-only origin main

# 2. Ganti contoh berikut dengan nomor GitHub Issue dan deskripsi aktual
BRANCH="issue/7-ketahanan-rekaman"
git switch -c "$BRANCH"

# 3. Implementasikan hanya scope issue tersebut
# Jalankan test, lint, dan build yang relevan

# 4. Push branch dan buat PR dengan base branch main
git push -u origin "$BRANCH"
```

Setelah PR dibuat:

- Hubungkan PR ke issue dengan `Closes #<github-issue-number>`.
- Jelaskan ringkasan perubahan, alasan, cara pengujian, hasil CI, risiko, dan screenshot/rekaman bila perubahan UI memerlukannya.
- Pastikan base branch PR adalah `main`, bukan branch lain.
- Minta review sesuai aturan tim dan tunggu seluruh required checks hijau.
- Merge menggunakan **Squash and Merge**; jangan memilih Create a merge commit atau Rebase and merge.
- Hapus branch setelah merge.

Jangan mulai branch issue baru dari branch issue lain. Selalu mulai dari `main` terbaru. Jika ada konflik karena `main` bergerak, sinkronkan branch pekerjaan dengan `main` menggunakan prosedur yang disepakati tim, kemudian jalankan ulang test sebelum merge.

## 4. Pull Request & review

PR harus memuat:

- GitHub Issue yang ditangani dan acceptance criteria yang dipenuhi.
- Ringkasan perubahan yang benar-benar dibuat.
- Pengujian yang dijalankan dan hasil aktualnya; jangan menulis test lulus bila belum dijalankan.
- Dampak ke database, permission, storage, performa, privasi, atau kompatibilitas bila relevan.
- Screenshot/video untuk perubahan UI yang perlu diverifikasi secara visual.

Aturan merge:

1. Branch target harus `main`.
2. Check "Build, Lint & Unit Tests" harus lulus. Workflow `android-ci.yml` menjalankan unit test `:dsp` dan `:app`, lint, `assembleDebug`, `assembleRelease` (R8) dan `check_sherpa_16kb.sh`.
3. PR dibaca dan disetujui sebelum merge. Repo saat ini belum punya kolaborator lain, sehingga syarat approval otomatis belum diaktifkan di ruleset. Aktifkan setelah ada reviewer.
4. Semua komentar review yang blocking harus diselesaikan.
5. Merge akhir ke `main` dilakukan oleh pemilik repo setelah review dan required checks lengkap.
6. Gunakan **Squash and Merge**.
7. PR yang belum memenuhi acceptance criteria tidak boleh di-merge hanya karena CI hijau.

## 5. Proteksi `main`

Ruleset "Protect main" (aktif) menerapkan:

- Penghapusan branch `main` dilarang.
- Force push dilarang (non-fast-forward).
- Required status check: "Build, Lint & Unit Tests".

Pengaturan repo: hanya Squash and Merge yang diizinkan (judul dan isi commit diambil dari judul dan isi PR), dan branch dihapus otomatis setelah merge.

Belum diterapkan: syarat PR dengan approval (menunggu kolaborator). Penegakan ruleset juga belum dibuktikan lewat PR yang sengaja gagal check; lakukan ini sebelum mengklaim `main` terlindungi.

## 6. Format commit

Gunakan Conventional Commits agar maksud perubahan mudah dibaca. Gunakan scope yang menunjuk area perubahan, dan judul dalam bahasa Indonesia yang santai tetapi masuk akal. Judul menyebut apa perubahannya, bukan menyuruh. Istilah Inggris yang lazim (play, mute, notif) boleh dipakai. Tidak ada kata ganti orang pertama.

```text
fix(audio): fitur memulihkan rekaman terputus saat aplikasi dibuka
feat(i18n): terjemahan English dan localeConfig
test(data): tes migrasi Room v1 ke v2
chore(ci): pembaruan versi GitHub Actions
docs(vault): sinkronisasi dokumen dengan arah desain
```

Hindari commit dengan pesan generik seperti `update`, `fix`, atau `changes`. Riwayat final `main` akan dirapikan oleh Squash and Merge; tulis squash commit title/description yang mewakili seluruh perubahan dalam issue.

## 7. Keamanan repository

Jangan pernah melakukan commit terhadap:

- **Kredensial rilis:** `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, service account JSON, token, atau credential Play Console.
- **Model Noise Reduction dan file model besar lain:** `*.onnx`, `*.bin`, `*.tflite`, dan file model/token terkait. Simpan mekanisme pengambilan, versi, lisensi, dan SHA-256 checksum; jangan memasukkan model besar langsung ke Git tanpa keputusan eksplisit.
- **Artefak build dan audio pribadi:** `build/`, `.gradle/`, `*.apk`, `*.aab`, `*.wav` hasil uji pribadi, serta data pengguna.

Simpan signing key dan kredensial di luar repository. Jangan mengirim secret ke log CI. Gunakan GitHub Actions Secrets/Environments hanya bila pipeline memang membutuhkan signing atau publikasi otomatis, dengan permission minimum.

## 8. Batas tanggung jawab dokumen

Dokumen ini mengatur kolaborasi Git/GitHub. Dokumen ini **bukan** instruksi implementasi untuk AI/agent dan tidak mengharuskan penggunaan tool coding tertentu. Keputusan teknis aplikasi tetap mengikuti spesifikasi, issue, dan acceptance criteria masing-masing.
