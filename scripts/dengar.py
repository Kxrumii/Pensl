#!/usr/bin/env python3
"""Render file dengar untuk efek mesin audio.

Pemakaian: dengar.py <folder_bahan> <folder_hasil> [--alat build/engine-plain/engine_render]

Tiap berkas audio di folder bahan diubah ke cache PCM 48 kHz stereo, lalu dirender dengan setelan halus,
sedang, dan ekstrem per efek. Kekerasan suara tiap hasil disamakan dengan suara asli (puncak tetap di bawah
-1 dBFS) supaya yang dibandingkan karakternya, bukan volumenya. Butuh ffmpeg.
"""
import argparse
import array
import math
import pathlib
import re
import struct
import subprocess
import sys
import tempfile

AUDIO = {".wav", ".flac", ".mp3", ".ogg", ".oga", ".opus", ".m4a"}
LEVELS = ("1-halus", "2-sedang", "3-ekstrem")
TARGET_LUFS = -23.0
SUSUNAN = pathlib.Path(__file__).resolve().parent / "graf" / "kilau-senja.txt"
ARAH = (("naik", 0), ("turun", 1), ("dua-arah", 2))

# efek -> (yang perlu didengarkan, setelan per tingkat)
EFFECTS = {
    "01-saturation": ("Hangat lalu pecah dengan wajar, tanpa desis berlebihan.", [
        "saturation:driveDb=6", "saturation:driveDb=15,toneHz=8000", "saturation:driveDb=30,toneHz=6000"]),
    "02-tremolo": ("Denyut volume rata, tanpa klik pada bentuk persegi.", [
        "tremolo:rateHz=3,depth=0.35", "tremolo:rateHz=5,depth=0.7,stereoPhase=1",
        "tremolo:rateHz=9,depth=1,shape=1"]),
    "03-filter": ("Sapuan halus, resonansi tidak berdenging liar.", [
        "filter:mode=0,cutoffHz=4000", "filter:cutoffHz=900,q=2,lfoRateHz=0.3,lfoDepthOct=1.5",
        "filter:mode=2,cutoffHz=1200,q=8,lfoRateHz=2,lfoDepthOct=2.5"]),
    "04-chorus": ("Menebal dan melebar, tidak terasa fals pada tingkat halus dan sedang.", [
        "chorus:rateHz=0.5,depthMs=2,mix=0.35", "chorus:rateHz=0.8,depthMs=4,mix=0.5",
        "chorus:rateHz=2.5,depthMs=9,mix=0.7"]),
    "05-doubler": ("Seperti dua orang atau dua instrumen, bukan gema.", [
        "doubler:delayMs=15,detuneCents=5,mix=0.35", "doubler:delayMs=25,detuneCents=10,mix=0.5",
        "doubler:delayMs=45,detuneCents=22,mix=0.6"]),
    "06-delay": ("Ulangan bersih, ping-pong berpindah kiri-kanan, ulangan makin gelap, ekor tidak terpotong.", [
        "delay:timeMs=180,feedback=0.25,mix=0.2",
        "delay:timeMs=300,feedback=0.45,mix=0.35,pingPong=1,highCutHz=6000",
        "delay:timeMs=420,feedback=0.8,mix=0.5,pingPong=1,lowCutHz=300,highCutHz=3500,duck=0.5"]),
    "07-reverb": ("Ruangan terdengar wajar, ekor halus tanpa dengung logam.", [
        "reverb:size=0.3,decayS=1,mix=0.2", "reverb:size=0.6,decayS=2.5,mix=0.35",
        "reverb:size=1,decayS=8,mix=0.5,damping=0.3,preDelayMs=60"]),
}
PITCH = ["cents=15,mix=0.5", "semitones=4", "semitones=-12"]
EFFECTS["08-pitch"] = ("Bandingkan granular vs signalsmith: kekasaran, getaran, dan kejelasan.", [
    [("granular", "pitch:" + p), ("signalsmith", "pitch_hq:" + p)] for p in PITCH])
SHIMMER = ["size=0.6,decayS=3,amount=0.25,mix=0.25", "size=0.75,decayS=5,amount=0.5,mix=0.4",
           "size=1,decayS=10,amount=1,direction=2,mix=0.55"]
EFFECTS["09-shimmer"] = ("Kilau oktaf di ekor; bandingkan granular vs signalsmith. Ekstrem memakai dua arah.", [
    [("granular", f"shimmer:{s},algorithm=0"), ("signalsmith", f"shimmer:{s},algorithm=1")] for s in SHIMMER])


def run(cmd, **kw):
    return subprocess.run(cmd, check=True, capture_output=True, **kw)


def to_pcm(source, target):
    raw = run(["ffmpeg", "-v", "error", "-i", str(source), "-f", "f32le", "-ac", "2", "-ar", "48000", "-"]).stdout
    frames = len(raw) // 8
    header = b"FXPC" + struct.pack("<IIIQQ", 1, 2, 48000, frames, 0)
    target.write_bytes(header + raw[: frames * 8])
    return frames


def loudness(path):
    log = run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(path), "-af", "ebur128", "-f", "null", "-"]).stderr
    found = re.findall(r"I:\s+(-?[\d.]+) LUFS", log.decode(errors="replace"))
    return float(found[-1])


def peak(path):
    raw = run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-"]).stdout
    samples = array.array("f", raw)
    if not samples or any(not math.isfinite(s) for s in samples):
        raise SystemExit(f"hasil kosong atau berisi NaN: {path}")
    return max(abs(s) for s in samples), len(samples) // 2


def export(source, target, reference_lufs):
    """Tulis WAV 24-bit dengan kekerasan setara acuan. Mengembalikan (gain dB, puncak dBFS, detik)."""
    top, frames = peak(source)
    top_db = 20 * math.log10(max(top, 1e-9))
    gain = min(reference_lufs - loudness(source), -1.0 - top_db)
    target.parent.mkdir(parents=True, exist_ok=True)
    run(["ffmpeg", "-v", "error", "-y", "-i", str(source), "-af", f"volume={gain:.2f}dB", "-c:a", "pcm_s24le",
         str(target)])
    return gain, top_db + gain, frames / 48000


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("bahan", type=pathlib.Path)
    parser.add_argument("hasil", type=pathlib.Path)
    parser.add_argument("--alat", type=pathlib.Path,
                        default=pathlib.Path(__file__).resolve().parent.parent / "build/engine-plain/engine_render")
    args = parser.parse_args()
    if not args.alat.is_file():
        sys.exit(f"alat render belum dibangun: {args.alat}")
    sources = sorted(p for p in args.bahan.iterdir() if p.is_file() and p.suffix.lower() in AUDIO)
    if not sources:
        sys.exit(f"tidak ada berkas audio di {args.bahan}")

    rows = []
    with tempfile.TemporaryDirectory() as tmp:
        tmp = pathlib.Path(tmp)
        for source in sources:
            name = source.stem
            pcm = tmp / f"{name}.fxpc"
            to_pcm(source, pcm)
            dry = tmp / "asli.wav"
            run([str(args.alat), str(pcm), str(dry), "gain"])
            # Semua file, termasuk yang asli, disetel paling keras TARGET_LUFS supaya hasil efek yang
            # puncaknya lebih tajam masih punya ruang untuk disamakan kekerasannya.
            reference = min(loudness(dry), TARGET_LUFS)
            export(dry, args.hasil / "00-asli" / f"{name}.wav", reference)
            for effect, (_, settings) in EFFECTS.items():
                for level, setting in zip(LEVELS, settings):
                    variants = setting if isinstance(setting, list) else [("", setting)]
                    for label, spec in variants:
                        wet = tmp / "wet.wav"
                        run([str(args.alat), str(pcm), str(wet), spec])
                        suffix = f"-{label}" if label else ""
                        target = args.hasil / effect / f"{name}-{level}{suffix}.wav"
                        gain, top, seconds = export(wet, target, reference)
                        rows.append((target.relative_to(args.hasil), spec, gain, top, seconds))
            graph = SUSUNAN.read_text(encoding="utf-8")
            for label, direction in ARAH:
                variant = tmp / "graf.txt"
                variant.write_text(graph.replace("direction=0", f"direction={direction}"), encoding="utf-8")
                wet = tmp / "wet.wav"
                run([str(args.alat), str(pcm), str(wet), "--graph", str(variant)])
                target = args.hasil / "10-susunan" / f"{name}-{label}.wav"
                gain, top, seconds = export(wet, target, reference)
                rows.append((target.relative_to(args.hasil), f"{SUSUNAN.name}, direction={direction}", gain, top, seconds))
            print(f"selesai: {name}", flush=True)

    lines = ["# Daftar file dengar", "",
             "Mulai dari `00-asli`, lalu bandingkan dengan setelan sedang tiap efek. Pakai IEM atau headphone.", "",
             "## Yang didengarkan", ""]
    lines += [f"- **{effect}**: {what}" for effect, (what, _) in EFFECTS.items()]
    lines += ["- **10-susunan**: susunan harmoni dan kilau; kilau hanya muncul pada nada yang ditahan."]
    lines += ["", "## Setelan", "", "| Berkas | Setelan | Gain penyama (dB) | Puncak (dBFS) | Durasi (s) |",
              "|---|---|---|---|---|"]
    lines += [f"| {f} | `{s}` | {g:+.1f} | {t:.1f} | {d:.1f} |" for f, s, g, t, d in rows]
    (args.hasil / "daftar.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{len(rows)} file di {args.hasil}; puncak tertinggi {max(r[3] for r in rows):.1f} dBFS")


if __name__ == "__main__":
    main()
