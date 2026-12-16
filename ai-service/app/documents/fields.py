"""Fields read from a document's text: dates, the address, and facts for the profile. ID numbers are always masked.

OCR often drops spaces ("Billdate:02/11/2026"), so labels are matched with spaces optional. A value is kept only when its
label is found next to it: nothing is guessed.
"""

import re
from dataclasses import dataclass, field
from datetime import date

from ..extraction import amounts
from ..extraction.facts import PAN, Fact, mask  # the same PAN pattern that masks it
from .reader import Text

MIN_CONFIDENCE = 0.6  # below this mean OCR score, a document is unreadable
DATE = r"(\d{1,2})\s*[/.-]\s*(\d{1,2})\s*[/.-]\s*(\d{4})"


def label(*words: str) -> str:
    """A label that still matches when OCR drops the spaces in it."""
    return "(?:" + "|".join(r"\s*".join(map(re.escape, word.split())) for word in words) + ")"


ISSUED = label("bill date", "date of issue", "issue date", "issued on", "dated", "date of bill", "बिल की तारीख", "जारी करने की तारीख")
EXPIRES = label("valid till", "valid upto", "valid up to", "valid until", "expiry date", "expires on", "date of expiry",
                "agreement ends on", "end date", "वैध", "समाप्ति")
ADDRESS = label("address", "premises address", "पता")
TURNOVER = label("total turnover", "annual turnover", "turnover", "total sales", "कुल टर्नओवर")


@dataclass
class Reading:
    readable: bool
    issued_on: date | None = None
    expires_on: date | None = None
    address: str | None = None
    facts: list[Fact] = field(default_factory=list)


def labelled_date(text: str, name: str) -> date | None:
    match = re.search(name + r"\s*[:\-]?\s*" + DATE, text, re.IGNORECASE)
    if not match:
        return None
    day, month, year = map(int, match.groups())
    try:
        return date(year, month, day)
    except ValueError:
        return None  # not a real date: say nothing rather than guess


def labelled_address(text: str) -> str | None:
    match = re.search(ADDRESS + r"\s*[:\-]\s*(.+)", text, re.IGNORECASE)
    if not match:
        return None
    address = re.sub(r"\s+", " ", match.group(1)).strip(" ,.")
    return mask(address) if len(address) >= 8 else None


def read_fields(text: Text, document_type: str) -> Reading:
    readable = len(re.sub(r"\s", "", text.text)) >= 20 and (text.confidence is None or text.confidence >= MIN_CONFIDENCE)
    if not readable:
        return Reading(readable=False)

    reading = Reading(True, labelled_date(text.text, ISSUED), labelled_date(text.text, EXPIRES), labelled_address(text.text))
    confidence = 0.95 if text.confidence is None else round(text.confidence, 2)

    turnover = re.search(TURNOVER + r"\s*[:\-]?\s*(.{1,40})", text.text, re.IGNORECASE)
    if turnover:
        said = amounts.find(turnover.group(1))
        if len(said) >= 1:
            reading.facts.append(Fact("annual_turnover", said[0][0], confidence, mask(turnover.group(0).strip())))
    if document_type == "pan" and PAN.search(text.text):
        reading.facts.append(Fact("has_pan", True, confidence, "PAN [ID removed]"))
    return reading
