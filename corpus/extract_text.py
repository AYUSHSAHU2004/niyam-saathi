"""Extract text from every corpus PDF, page by page.

Usage:  python corpus/extract_text.py

Reads manifest.json and writes text/<name>.json for each document.
Page numbers are PDF page numbers (the first page is 1), not printed ones.
Pages without a text layer are read with OCR and marked needsReview, because
OCR can drop or misread a line. Compare them with the PDF before citing them.
"""

import hashlib
import json
import sys
from functools import cache
from pathlib import Path

import pypdfium2 as pdfium

CORPUS = Path(__file__).parent
REQUIRED = ("file", "title", "sourceUrl", "downloadDate", "version", "status", "pages", "sha256")
OCR_DPI = 150
LOW_CONFIDENCE = 0.8


def load_manifest(corpus: Path) -> list[dict]:
    return json.loads((corpus / "manifest.json").read_text(encoding="utf-8"))["documents"]


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def check_manifest(corpus: Path, documents: list[dict]) -> list[str]:
    """Return every mismatch between the manifest and the PDFs on disk."""
    problems = []
    listed = {d.get("file") for d in documents}
    for pdf in sorted(corpus.glob("*.pdf")):
        if pdf.name not in listed:
            problems.append(f"{pdf.name}: not listed in manifest.json")
    for d in documents:
        missing = [key for key in REQUIRED if not d.get(key)]
        if missing:
            problems.append(f"{d.get('file')}: manifest is missing {', '.join(missing)}")
            continue
        path = corpus / d["file"]
        if not path.exists():
            problems.append(f"{d['file']}: listed but not found")
        elif sha256(path) != d["sha256"]:
            problems.append(f"{d['file']}: file changed since it was listed")
    return problems


@cache
def ocr_engine():
    """Loaded only when a scanned page is found."""
    from rapidocr_onnxruntime import RapidOCR

    return RapidOCR(text_score=0)  # keep weak lines, so nothing disappears silently


def ocr_page(page) -> list[tuple[str, float]]:
    """Return (text, confidence) for each line on a scanned page.

    use_cls is off because the upside-down check flipped an upright line in the
    2021 order, which lost a mandatory document.
    """
    lines, _ = ocr_engine()(page.render(scale=OCR_DPI / 72).to_numpy(), use_cls=False)
    return [(text, float(confidence)) for _, text, confidence in lines or []]


def extract_pages(path: Path, ocr=ocr_page) -> list[dict]:
    pages = []
    pdf = pdfium.PdfDocument(path)
    for number, page in enumerate(pdf, start=1):
        text = page.get_textpage().get_text_bounded().replace("\r\n", "\n").strip()
        if text:
            pages.append({"page": number, "method": "text", "needsReview": False, "text": text})
        else:
            lines = ocr(page)
            pages.append({
                "page": number,
                "method": "ocr",
                "needsReview": True,
                "lowConfidenceLines": [line for line, confidence in lines if confidence < LOW_CONFIDENCE],
                "text": "\n".join(line for line, _ in lines),
            })
    pdf.close()
    return pages


def is_up_to_date(output: Path, document: dict) -> bool:
    return output.exists() and json.loads(output.read_text(encoding="utf-8"))["sha256"] == document["sha256"]


def main() -> int:
    documents = load_manifest(CORPUS)
    problems = check_manifest(CORPUS, documents)
    if problems:
        print("\n".join(problems))
        return 1

    (CORPUS / "text").mkdir(exist_ok=True)
    for d in documents:
        output = CORPUS / "text" / f"{Path(d['file']).stem}.json"
        if is_up_to_date(output, d):
            print(f"{d['file']}: up to date", flush=True)
            continue
        pages = extract_pages(CORPUS / d["file"])
        result = {"file": d["file"], "sha256": d["sha256"], "pages": pages}
        output.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
        scanned = sum(p["method"] == "ocr" for p in pages)
        print(f"{d['file']}: {len(pages)} pages, {scanned} by OCR", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
