---
name: Feature Task
about: Tugas pengembangan fitur, modul, atau pekerjaan backlog VOCA
labels: feature
---

## Dependensi
Issue yang harus selesai lebih dulu (`#nomor`), atau `-` bila tidak ada.

## Target
Perkiraan tanggal atau gate rilis (mis. build pengaman, canvas ringkas, submit Production).

## Keputusan Terkait (opsional)
Rujukan ke catatan keputusan di `VOCA-Vault` (mis. `D-0xx`) bila ada.

## Deskripsi Tugas
Jelaskan ruang lingkup fitur atau modul yang dikerjakan dan alasannya. Bedakan kondisi saat ini, usulan, dan keputusan yang sudah disetujui.

## Acceptance Criteria
- [ ] Kriteria 1
- [ ] Kriteria 2
- [ ] Semua teks UI lewat resource dan kuncinya ada di bahasa Indonesia dan English
- [ ] Unit test dan lint relevan lulus (`./gradlew :dsp:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`)

## Di Luar Cakupan
Hal yang sengaja tidak dikerjakan di issue ini.

> Branch: `issue/<nomor-issue>-<deskripsi-singkat>`, dibuat dari `main` terbaru dan di-PR langsung ke `main`.
