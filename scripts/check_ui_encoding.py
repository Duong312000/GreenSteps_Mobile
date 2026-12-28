"""Detect accidental UTF-8/Unicode corruption; never rewrite app source."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1] / "app" / "src"
SOURCE_EXT = {".java", ".kt", ".xml", ".json"}
LITERAL = re.compile(r'"([^"\\]*(?:\\.[^"\\]*)*)"')
SUSPICIOUS = re.compile(r"[A-Za-z]\?[A-Za-z]|\?\?[A-Za-z]|[A-Za-z]\?\?")
issues = []
for path in sorted(ROOT.rglob("*")):
    if path.suffix not in SOURCE_EXT or not path.is_file():
        continue
    rel = path.relative_to(ROOT).as_posix()
    try:
        text = path.read_text(encoding="utf-8-sig")
    except UnicodeError:
        issues.append((rel, 0, "invalid UTF-8"))
        continue
    for i, line in enumerate(text.split("\n"), 1):
        if "\ufffd" in line or any(ord(ch) < 32 and ch not in "\t\r" for ch in line):
            issues.append((rel, i, "replacement/control character"))
        # Test fixtures may intentionally exercise malformed input; suspicious
        # question marks in production UI strings are always worth review.
        if not rel.startswith("main/"):
            continue
        for part in LITERAL.findall(line):
            if not SUSPICIOUS.search(part):
                continue
            if "http" in part or "\\?" in part or re.match(r"^[a-zA-Z0-9_./-]+\?", part):
                continue
            issues.append((rel, i, "possible lost Vietnamese diacritic"))
            break

for rel, line, reason in issues:
    print(f"{rel}:{line}: {reason}")
if issues:
    print(f"Review {len(issues)} potential encoding errors; nothing rewritten.")
    sys.exit(1)
print("UI source encoding check passed (heuristic, not a translation audit).")
