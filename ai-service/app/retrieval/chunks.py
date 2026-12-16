"""Splits the extracted corpus text into passages with file, page and clause, for explanations and citations only.

The text comes from corpus/text/*.json (made by corpus/extract_text.py). Superseded documents and superseded pages are left
out, so a passage never cites material that no longer applies.
"""

import hashlib
import json
import re
from dataclasses import dataclass
from pathlib import Path

MAX_CHARS = 900

# Lines that start a clause, and how the clause is named. The first match wins.
# A numbered clause keeps only its number, because the same numbering is used for regulations and for schedule items.
HEADINGS = [
    (re.compile(r"^Q\.?\s?(\d{1,3})\s*[.:)]"), "Q{}"),
    (re.compile(r"^([ABC]\d?)\s*:\s*List", re.I), "List {}"),
    (re.compile(r"^(\d\.\d{1,2}(?:\.\d{1,2})*)\s+[A-Z(]"), "{}"),
]
# "Annexure 1", "Schedule 4" or "Part II" is a heading only on a short line that does not go on as a sentence,
# so "Annexure-1 and copies of documents" is not one
TITLE = re.compile(r"^(Annexure|Schedule|Part)[\s-]*([0-9IVXl]+)\b(?!\s+[a-z])", re.I)
# Running headers and footers repeated on every page
BOILERPLATE = re.compile(r"^(Version\s*\W{0,3}\s*II\b|Food Safety Compliance System|Page \d+ of \d+|\d{1,3}$)")


@dataclass(frozen=True)
class Chunk:
    id: str
    file: str
    page: int
    clause: str | None
    text: str


def heading(line: str) -> str | None:
    line = line.strip()
    for pattern, name in HEADINGS:
        match = pattern.match(line)
        if match:
            return name.format(*match.groups())
    match = TITLE.match(line)
    if match and len(line) <= 60:
        number = "1" if match.group(2) == "l" else match.group(2)  # OCR reads "1" as "l"
        return f"{match.group(1).capitalize()} {number}"
    return None


def page_chunks(file: str, page: int, text: str) -> list[Chunk]:
    """Cuts a page at clause headings, then packs the pieces into passages of at most MAX_CHARS."""
    blocks: list[tuple[str | None, list[str]]] = []
    clause = None
    for line in text.splitlines():
        line = " ".join(line.split())
        if not line or BOILERPLATE.match(line):
            continue
        found = heading(line)
        if found or not blocks:
            clause = found or clause
            blocks.append((clause, []))
        blocks[-1][1].append(line)

    chunks: list[Chunk] = []
    for clause, lines in blocks:
        current: list[str] = []
        for line in lines:
            if current and len(" ".join(current + [line])) > MAX_CHARS:
                chunks.append(Chunk("", file, page, clause, " ".join(current)))
                current = current[-1:]  # one line of overlap keeps a sentence that runs across the cut
            current.append(line)
        if current:
            chunks.append(Chunk("", file, page, clause, " ".join(current)))

    stem = Path(file).stem
    return [Chunk(f"{stem}:p{page}:{n}", c.file, c.page, c.clause, c.text) for n, c in enumerate(chunks)]


def corpus_chunks(corpus: Path) -> list[Chunk]:
    manifest = json.loads((corpus / "manifest.json").read_text(encoding="utf-8"))["documents"]
    chunks: list[Chunk] = []
    for document in manifest:
        if document["status"] == "SUPERSEDED":
            continue
        superseded = set(document.get("supersededPages", []))
        pages = json.loads((corpus / "text" / f"{Path(document['file']).stem}.json").read_text(encoding="utf-8"))["pages"]
        for page in pages:
            if page["page"] not in superseded:
                chunks.extend(page_chunks(document["file"], page["page"], page["text"]))
    return chunks


def fingerprint(chunks: list[Chunk]) -> str:
    """Changes whenever a passage changes, so the stored index can be rebuilt."""
    digest = hashlib.sha256()
    for chunk in chunks:
        digest.update(f"{chunk.id}|{chunk.clause}|{chunk.text}\n".encode())
    return digest.hexdigest()
