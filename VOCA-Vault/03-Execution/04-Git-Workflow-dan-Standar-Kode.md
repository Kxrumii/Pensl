---
title: "Git Workflow & Standar Kode — VOCA"
tags: [voca, git, github, pull-request, conventions]
status: accepted
---

# Git Workflow & Standar Kode Tim

Kembali ke [[README|Beranda VOCA]].

Workflow repository VOCA mengikuti pola yang digunakan pada proyek Sistem Bimbingan Skripsi (SBS): `main` sebagai satu-satunya branch integrasi, pekerjaan dilacak melalui GitHub Issues, dan setiap issue dikerjakan pada branch tersendiri. Tidak ada branch `develop`.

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

Gunakan nomor GitHub Issue aktual, bukan ID internal backlog `VOCA-xx`:

```text
issue/<github-issue-number>-<short-description>
```

Contoh:

```text
issue/4-room-storage
issue/8-practice-screen
issue/21-github-actions-ci
```

`VOCA-01`, `VOCA-02`, dan seterusnya hanyalah ID internal untuk mengurutkan backlog. Simpan pemetaan `VOCA-ID ↔ GitHub Issue number/URL` pada issue tracker atau Project.

## 3. Alur kerja satu issue

```bash
# 1. Pastikan working tree bersih dan main terbaru
git status --short
git switch main
git pull --ff-only origin main

# 2. Ganti contoh berikut dengan nomor GitHub Issue dan deskripsi aktual
BRANCH="issue/123-room-storage"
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
2. Required GitHub Actions checks harus lulus, minimal `lintDebug`, `testDebugUnitTest`, dan `assembleDebug` untuk baseline CI.
3. Minimal satu reviewer selain author memberikan approval, kecuali aturan repo/tim yang lebih ketat berlaku.
4. Semua komentar review yang blocking harus diselesaikan.
5. Hanya project owner yang melakukan merge akhir ke `main`, setelah review dan required checks lengkap.
6. Gunakan **Squash and Merge**.
7. PR yang belum memenuhi acceptance criteria tidak boleh di-merge hanya karena CI hijau.

## 5. Proteksi `main`

Konfigurasikan Ruleset/Branch Protection untuk `main`:

- Wajibkan Pull Request sebelum merge.
- Wajibkan required status checks dari workflow CI.
- Wajibkan approval review dan penyelesaian conversation sesuai pengaturan tim.
- Pada repository settings, aktifkan **Squash and Merge** sebagai metode merge yang digunakan; nonaktifkan metode merge lain bila ingin mencegah inkonsistensi.
- Larang force-push dan penghapusan branch `main`.
- Batasi hak update/bypass `main` sehingga hanya project owner yang memiliki kewenangan merge akhir ke `main`; anggota lain tetap dapat membuat branch issue, membuka PR, memberi review, dan mengerjakan CI.
- Pastikan tidak ada workflow atau token anggota tim yang dapat melewati proteksi tanpa alasan yang disetujui.

Periksa ulang nama required checks setelah workflow GitHub Actions dibuat, karena nama job yang dipilih di GitHub harus sama persis dengan nama yang diwajibkan oleh ruleset.

## 6. Format commit

Gunakan Conventional Commits agar maksud perubahan mudah dibaca. Cantumkan ID internal VOCA bila relevan:

```text
feat(VOCA-05): add AudioRecord WAV writer
fix(VOCA-08): prevent timer drift after pause and resume
test(VOCA-13): cover recording interruption edge cases
chore(VOCA-01): configure Android CI workflow
docs(VOCA-14): add Play Store privacy policy
```

Hindari commit dengan pesan generik seperti `update`, `fix`, atau `changes`. Riwayat final `main` akan dirapikan oleh Squash and Merge; tulis squash commit title/description yang mewakili seluruh perubahan dalam issue.

## 7. Keamanan repository

Jangan pernah melakukan commit terhadap:

- **Kredensial rilis:** `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, service account JSON, token, atau credential Play Console.
- **Model AI berukuran besar:** `*.onnx`, `*.bin`, `*.tflite`, dan file model/token terkait. Simpan mekanisme pengambilan, versi, lisensi, dan SHA-256 checksum; jangan memasukkan model besar langsung ke Git tanpa keputusan eksplisit.
- **Artefak build dan audio pribadi:** `build/`, `.gradle/`, `*.apk`, `*.aab`, `*.wav` hasil uji pribadi, serta data pengguna.

Simpan signing key dan kredensial di luar repository. Jangan mengirim secret ke log CI. Gunakan GitHub Actions Secrets/Environments hanya bila pipeline memang membutuhkan signing atau publikasi otomatis, dengan permission minimum.

## 8. Batas tanggung jawab dokumen

Dokumen ini mengatur kolaborasi Git/GitHub. Dokumen ini **bukan** instruksi implementasi untuk AI/agent dan tidak mengharuskan penggunaan tool coding tertentu. Keputusan teknis aplikasi tetap mengikuti spesifikasi, issue, dan acceptance criteria masing-masing.
