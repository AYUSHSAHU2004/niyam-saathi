"""Checks on the real corpus. Run extract_text.py first, then: pytest corpus"""

import json
import shutil
from pathlib import Path
from urllib.parse import urlparse

import pytest

from extract_text import CORPUS, check_manifest, extract_pages, load_manifest

DOCUMENTS = load_manifest(CORPUS)


def extracted(file: str) -> list[dict]:
    path = CORPUS / "text" / f"{Path(file).stem}.json"
    return json.loads(path.read_text(encoding="utf-8"))["pages"]


def flat(text: str) -> str:
    """Ignore spacing, which OCR often loses."""
    return "".join(text.split()).lower()


def test_manifest_matches_the_files_on_disk():
    assert check_manifest(CORPUS, DOCUMENTS) == []


def test_unlisted_and_changed_files_are_reported(tmp_path):
    source = CORPUS / "foscos-registration-documents.pdf"
    shutil.copy(source, tmp_path / "unlisted.pdf")
    (tmp_path / source.name).write_bytes(b"changed")
    entry = next(d for d in DOCUMENTS if d["file"] == source.name)

    problems = check_manifest(tmp_path, [entry])

    assert problems == [
        "unlisted.pdf: not listed in manifest.json",
        f"{source.name}: file changed since it was listed",
    ]


@pytest.mark.parametrize("document", DOCUMENTS, ids=lambda d: d["file"])
def test_source_is_a_government_site(document):
    assert urlparse(document["sourceUrl"]).hostname.endswith(".gov.in")


@pytest.mark.parametrize("document", DOCUMENTS, ids=lambda d: d["file"])
def test_every_page_has_text_and_a_page_number(document):
    pages = extracted(document["file"])
    assert [p["page"] for p in pages] == list(range(1, document["pages"] + 1))
    assert all(p["text"] for p in pages)


@pytest.mark.parametrize("document", DOCUMENTS, ids=lambda d: d["file"])
def test_ocr_pages_are_marked_for_review(document):
    assert all(p["needsReview"] == (p["method"] == "ocr") for p in extracted(document["file"]))


def test_weak_ocr_lines_are_kept_and_flagged():
    scanned = CORPUS / "order-2021-03-19-kob-documents.pdf"
    page = extract_pages(scanned, ocr=lambda page: [("clear", 0.99), ("smudged", 0.2)])[0]
    assert page["method"] == "ocr"
    assert page["text"] == "clear\nsmudged"
    assert page["lowConfidenceLines"] == ["smudged"]


@pytest.mark.parametrize("file, page, phrase", [
    ("order-2026-03-13-turnover-threshold.pdf", 1, "This supersedes all other earlier orders and regulations"),
    ("faq-2026-03-27-licensing-amendment.pdf", 2, "What are the revised turnover thresholds"),
    ("regulations-compendium-2021-08-04.pdf", 1, "These regulations shall come into force on or after"),
    ("faq-2022-12-21-licensing.pdf", 11, "FBO selling his/her products through his/her own e-Commerce"),
    ("gazette-2026-03-10-licensing-amendment.pdf", 4, "The Food Authority may specify turnover threshold"),
    ("gazette-2026-06-23-licensing-second-amendment.pdf", 3, "shall not be applicable to non-manufacturing food businesses"),
    ("foscos-2026-04-02-kob-eligibility.pdf", 9, "Head Office/Registered Office"),
    ("regulations-2011-licensing-original.pdf", 7, "List of food business falling under the purview of Central Licensing Authority"),
    # OCR lost this line until the upside-down check was turned off.
    ("order-2021-03-19-kob-documents.pdf", 2, "Proof of possession of premises"),
])
def test_known_text_is_on_the_expected_page(file, page, phrase):
    assert flat(phrase) in flat(extracted(file)[page - 1]["text"])
