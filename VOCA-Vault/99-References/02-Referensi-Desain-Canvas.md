---
title: "Referensi desain canvas dan latihan"
type: references
status: needs-review
updated: 2026-12-18
tags: [voca, redesign, references, ux]
---

# Referensi desain canvas dan latihan

[[01-Product/03-Redesign-Ruang-Latihan|Peta redesign]] · [[06-Project-Management/02-Decision-Log|Decision Log]]

## Pola yang dipelajari

Referensi ditinjau pada **17 Desember 2026**. Kolom kanan berisi penerapan yang dipertimbangkan untuk VOCA. Fitur pada produk rujukan tidak dengan sendirinya menjadi syarat v1.

| Referensi | Pola untuk VOCA |
|---|---|
| [PureRef Canvas](https://pureref.com/handbook/canvas/) dan [Arrange](https://pureref.com/handbook/images/organize/) | Grid, snapping, kunci posisi, penataan objek dan eksplorasi Freeform |
| [Widget Android](https://developer.android.com/develop/ui/views/appwidgets/overview) | Perubahan ukuran dan isi panel sesuai ruang |
| [Canva Page View](https://www.canva.com/help/page-view-settings/) dan [Manage Pages](https://www.canva.com/help/manage-pages/) | Thumbnail, overview, tambah, duplikasi, pengurutan dan penghapusan halaman |
| [Keynote Presenter Display](https://support.apple.com/en-mo/guide/keynote/tana4da2681/mac) dan [Canva Presentations](https://www.canva.com/presentations/) | Menata slide, catatan, preview dan timer untuk presenter |
| [PowerPoint Slide Master](https://support.microsoft.com/en-us/powerpoint/training/what-is-a-slide-master-in-powerpoint) dan [Rehearse Timings](https://support.microsoft.com/en-gb/powerpoint/training/rehearse-and-time-the-delivery-of-a-presentation) | Layout bersama dan pengukuran waktu per slide |
| [OBS Studio](https://obsproject.com/kb/OBS-studio-overview) dan [Scene Items](https://docs.obsproject.com/frontends) | Satu sumber dengan penempatan berbeda di beberapa scene serta kontrol rekam terpusat |
| [Figma Components](https://help.figma.com/hc/en-us/articles/360038665934-Edit-main-components) | Membedakan perubahan bersama dan properti lokal |
| [ProPresenter](https://support.renewedvision.com/hc/en-us/articles/360053250613-Using-Timers-on-Stage-Screens) | Tampilan timer tertaut, peringatan bertahap dan overtime |
| [Blender Nodes](https://docs.blender.org/manual/en/latest/interface/controls/nodes/parts.html) dan [Shortcuts](https://support.apple.com/en-ca/guide/shortcuts/-apdfbdbd7123/ios) | Koneksi input/output yang kompatibel serta aturan pemicu dan aksi |
| [PromptSmart](https://www.promptsmart.com/help.html) dan [Teleprompter](https://www.teleprompter.com/faq/how-do-i-make-a-video-recording-with-a-script) | Mengikuti ucapan, gulir naskah dan rekam |
| [Moises](https://help.moises.ai/hc/en-us/articles/10138829000988-How-do-I-use-Sections) dan [Stage Traxx](https://stagetraxx.com/docs/v4/interface-overview/) | Mengulang bagian lagu, lirik, PDF dan kontrol media |
| [Nuendo ADR](https://www.steinberg.help/r/nuendo/15.0/en/cubase_nuendo/topics/adr/adr_rehearsing_takes_t.html) dan [BandLab](https://help.bandlab.com/hc/en-us/articles/360025805834-Fixing-Bluetooth-Distortion-and-Latency) | Latihan dubbing, pengulangan take dan risiko latency |

## Batas teknis untuk diuji

- Tentukan layout dari [ukuran jendela](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes). Pertimbangkan [perubahan Android 16](https://developer.android.com/about/versions/16/behavior-changes-16), [target sentuh minimal 48 dp](https://developer.android.com/guide/topics/ui/accessibility/views/apps-views) dan [aksi aksesibilitas Compose](https://developer.android.com/develop/ui/compose/accessibility/semantics).
- Lihat [waktu monotonik](https://developer.android.com/reference/android/os/SystemClock), [layar tetap menyala](https://developer.android.com/develop/background-work/background-tasks/awake/screen-on) dan [alarm](https://developer.android.com/develop/background-work/services/alarms) untuk membedakan timer sesi dari alarm background.
- Untuk materi, bandingkan [rendering PDF](https://developer.android.com/develop/ui/views/layout/pdf/pdf-viewer), [ekspor PowerPoint ke PDF](https://support.microsoft.com/en-us/powerpoint/training/save-powerpoint-presentations-as-pdf-files) dan [dukungan format Media3](https://developer.android.com/media/media3/exoplayer/supported-formats).
- [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer) dapat menggunakan server dan tidak dirancang untuk pengenalan terus-menerus. Periksa [akses mikrofon bersama](https://developer.android.com/media/platform/sharing-audio-input) dan [latency Android](https://developer.android.com/ndk/guides/audio/audio-latency) sebelum menjanjikan dukungan offline maupun sinkronisasi saat merekam.

Kebijakan Google Play dan risiko tenggat dirangkum di [[03-Execution/05-Rilis-Bertahap-dan-Validasi]].
