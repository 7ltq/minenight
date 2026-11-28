from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "src/main/java"
CONFIG = ROOT / "src/main/resources/defaults"
CALLS = re.compile(r"\b(sendMessage|sendRichMessage|sendPlainMessage|broadcastMessage|broadcast|joinMessage|quitMessage|sendActionBar)\s*\(\s*")
FORMATTED = re.compile(r"(?:de\.minenight\.allinone\.)?MineNightMessages\.format\s*\(")
errors = []
count = 0

for path in SOURCE.rglob("*.java"):
    source = path.read_text(encoding="utf-8")
    for match in CALLS.finditer(source):
        args = source[match.end():]
        method = match.group(1)
        if method in {"joinMessage", "quitMessage"} and re.match(r"null\s*\)", args):
            continue
        if method == "sendActionBar" and path.name == "MineNightTab.java":
            continue
        if FORMATTED.match(args):
            count += 1
        else:
            errors.append(f"{path.relative_to(ROOT)}:{source.count(chr(10), 0, match.start()) + 1}: unformatted {method}")
    if '§8[§9MineNight§8]' in source:
        errors.append(f"{path.relative_to(ROOT)}: legacy chat prefix")

for path in CONFIG.rglob("*.yml"):
    source = path.read_text(encoding="utf-8")
    if '§8[§9MineNight§8]' in source or re.search(r"(?m)^\s+prefix:\s*['\"].*MineNight", source):
        errors.append(f"{path.relative_to(ROOT)}: redundant chat prefix")

rtp = (SOURCE / "de/minenight/rtp/MineNightRTP.java").read_text(encoding="utf-8")
if re.search(r'\breply\s*\([^,]+,\s*"searching"', rtp):
    errors.append("RTP search progress must remain silent")

if errors:
    sys.exit("\n".join(errors))
print(f"Verified {count} formatted message call sites")
