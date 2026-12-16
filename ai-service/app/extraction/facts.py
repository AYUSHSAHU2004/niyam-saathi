"""The fields an extractor may fill, and the checks every answer goes through, whichever extractor made it.

A fact is null unless the words that state it are in the transcript: an extractor never guesses (Phase 11). Facts only:
the pathway is decided by the rules engine in the orchestrator, and it is not a field here (Hard rule 2).
"""

import os
import re
from dataclasses import dataclass
from functools import cache
from pathlib import Path
from typing import Any

import yaml

from . import amounts

# OCR reads digits as look-alike letters ("AAAAAO00OA"), so those count too: a misread PAN must still be masked
PAN = re.compile(r"\b[A-Z]{5}\s?[0-9OIlS]{4}\s?[A-Z]\b", re.IGNORECASE)
LONG_NUMBER = re.compile(r"\b\d(?:[ -]?\d){11,}\b")  # Aadhaar, FSSAI licence numbers


@dataclass(frozen=True)
class Field:
    name: str
    type: str                 # boolean, number, enum or list
    question: str             # in English
    values: dict[str, str]    # allowed values with their English names, for enum and list


@dataclass(frozen=True)
class Fact:
    field: str
    value: Any                # null when it was not stated
    confidence: float | None
    evidence_quote: str | None

    @staticmethod
    def unknown(field: str) -> "Fact":
        return Fact(field, None, None, None)


@cache
def fields() -> dict[str, Field]:
    folder = Path(os.environ.get("RULES_DIR", Path(__file__).resolve().parents[3] / "rules"))
    spec = yaml.safe_load((folder / "fields.yaml").read_text(encoding="utf-8"))
    return {f["name"]: Field(f["name"], f["type"], f["question"]["en"],
                             {key: names["en"] for key, names in f.get("values", {}).items()})
            for f in spec["fields"]}


def mask(text: str) -> str:
    """ID numbers never leave this service (Hard rule 9)."""
    return LONG_NUMBER.sub("[ID removed]", PAN.sub("[ID removed]", text))


def flat(text: str) -> str:
    return " ".join(text.lower().split())


def checked(field: Field, value: Any, confidence: float | None, quote: str | None, transcript: str) -> Fact:
    """Keeps a value only if it fits the field and its quote is really in the transcript."""
    if value is None or not quote or flat(quote) not in flat(transcript):
        return Fact.unknown(field.name)
    if field.type == "number":
        # Trust the digits in the user's own words over the extractor's arithmetic
        said = amounts.find(quote)
        value = said[0][0] if len(said) == 1 else value
        if isinstance(value, bool) or not isinstance(value, (int, float)) or value < 0 or value != int(value):
            return Fact.unknown(field.name)
        value = int(value)
    elif field.type == "boolean" and not isinstance(value, bool):
        return Fact.unknown(field.name)
    elif field.type == "enum" and value not in field.values:
        return Fact.unknown(field.name)
    elif field.type == "list":
        if not isinstance(value, list) or not value or not set(value) <= set(field.values):
            return Fact.unknown(field.name)
        value = [key for key in field.values if key in value]  # the order of fields.yaml
    if confidence is not None:
        confidence = min(1.0, max(0.0, float(confidence)))
    return Fact(field.name, value, confidence, mask(quote))
