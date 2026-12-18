---
title: "Panduan Pemeliharaan Vault"
type: documentation-standard
status: maintained
updated: 2026-12-02
tags: [voca, documentation, obsidian]
---

# Panduan Pemeliharaan Vault

Kembali ke [[README|Beranda VOCA]].

## Struktur dan metadata

- Gunakan nama file yang deskriptif, konsisten, dan tidak memakai emoji dekoratif.
- Satu dokumen memiliki satu tujuan utama; hindari menyalin isi panjang yang sama di banyak tempat.
- Gunakan frontmatter minimal: `title`, `type`, `status`, `updated`/`reviewed`, dan `tags`.
- Status yang disarankan: `draft`, `needs-review`, `accepted`, `validated`, `deprecated`.
- Hindari status `finalized` bila masih ada angka/keputusan yang belum diuji.

## Bahasa dan isi

- Gunakan Bahasa Indonesia yang profesional, santai, dan jelas; istilah teknis tetap dalam bahasa aslinya bila lebih tepat.
- Pisahkan fakta, asumsi, keputusan, dan rekomendasi.
- Setiap angka performa harus memiliki metode ukur dan perangkat pengujian.
- Setiap kebijakan eksternal harus memiliki tautan dan tanggal pemeriksaan.
- Hindari klaim “wajib”, “akurat”, “aman”, “100% privat”, dan “tanpa risiko” tanpa bukti yang mendukung.

## Obsidian

- Gunakan wiki links dengan path lengkap bila nama file mungkin ambigu.
- Periksa tautan setelah memindahkan atau mengganti nama file.
- Jangan memasukkan secrets, data audio pribadi, credentials, atau binary model ke vault.
- Decision Log menjadi tempat sumber kebenaran untuk perubahan keputusan lintas dokumen.
