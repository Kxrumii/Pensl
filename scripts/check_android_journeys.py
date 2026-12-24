"""Tolak laporan kosong atau perjalanan wajib yang dilewati oleh runner Android."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

required = {
    ("id.voca.audio.SimpleLayoutTest", "controlsRemainReachableAcrossWindows"),
    ("id.voca.audio.EntryJourneyTest", "demoOpensPendarCanvas"),
    ("id.voca.audio.EntryJourneyTest", "sharedAudioOpensSimple"),
    ("id.voca.audio.EditorJourneyTest", "sampleToCanvasAndListRetainsPresetAndHistoryAcrossRecreation"),
    ("id.voca.audio.export.FrozenExportTest", "restoredPickerRendersOriginalRevision"),
}
passed = set()
for report in Path(sys.argv[1]).rglob("TEST-*.xml"):
    for case in ET.parse(report).iter("testcase"):
        key = case.get("classname"), case.get("name")
        if key in required:
            if any(case.find(tag) is not None for tag in ("skipped", "failure", "error")):
                sys.exit(f"Perjalanan gagal atau dilewati: {key}")
            passed.add(key)
if missing := required - passed:
    sys.exit(f"Perjalanan belum terverifikasi: {sorted(missing)}")
