"""The check every explanation passes before anyone sees it, whichever explainer wrote it.

Blocked, so never returned:
- words that claim approval, compliance or a guarantee (Hard rule 4), in English, Hinglish or Hindi
- a claim with no citation, or a citation that is not one of the sources this explanation was given (Hard rule 3)
- a claim that names a pathway the rules engine did not give, unless a rule for it is still open, as when the sources do
  not say whether a central licence is needed (Hard rule 2)
"""

import os
import re
from dataclasses import dataclass
from functools import cache
from pathlib import Path

import yaml

FORBIDDEN = [
    # English
    r"\bapproved\b", r"\bapproval\s+(is\s+)?(guaranteed|assured|certain|confirmed)", r"\bguarantee", r"\bassured\b",
    r"\byou\s+are\s+(fully\s+|now\s+)?compliant\b", r"\byou'?re\s+(fully\s+)?compliant\b", r"\bcertified\b",
    r"\bwill\s+(definitely|surely|certainly)\s+(get|be\s+given|receive)\b", r"\b100\s?%\s+(sure|safe|approv)",
    # Hinglish
    r"\bapprove\s+ho\s+(gaya|gayi|jayega|jaega|jaayega|jaaega)\b", r"\bpakk[ae]\s+(mil|approve|ho)\w*",
    r"\b(licen[cs]e|registration)\s+mil\s+(gaya|gayi|jayega|jaega)\b", r"\baap\s+compliant\s+(hain|ho)\b",
    r"\bgaurant", r"\bgarant",
    # Hindi
    r"मंज़ूर\s+हो\s+(गया|गई|जाएगा|जाएगी)", r"मंजूर\s+हो\s+(गया|गई|जाएगा|जाएगी)", r"पक्का\s+मिल", r"गारंटी", r"ग्यारंटी",
    r"अनुमोदित", r"स्वीकृत\s+हो\s+(गया|गई|जाएगा)", r"लाइसेंस\s+मिल\s+(गया|जाएगा)",
]
FORBIDDEN_PATTERN = re.compile("|".join(f"(?:{p})" for p in FORBIDDEN), re.IGNORECASE)

# How each pathway may be named in an explanation
PATHWAY_NAMES = {
    "REGISTRATION": [r"\bbasic\s+registration\b", r"बेसिक\s+रजिस्ट्रेशन"],
    "STATE_LICENCE": [r"\bstate\s+licen[cs]e\b", r"स्टेट\s+लाइसेंस", r"राज्य\s+लाइसेंस"],
    "CENTRAL_LICENCE": [r"\bcentral\s+licen[cs]e\b", r"सेंट्रल\s+लाइसेंस", r"केंद्रीय\s+लाइसेंस"],
}


@dataclass(frozen=True)
class Citation:
    file: str
    page: int
    clause: str | None
    quote: str


@dataclass(frozen=True)
class Claim:
    text: str
    citations: list[Citation]


class Blocked(Exception):
    """The explanation must not be shown. The reasons say which claim broke which rule."""

    def __init__(self, reasons: list[str]):
        super().__init__("; ".join(reasons))
        self.reasons = reasons


def flat(text: str) -> str:
    return re.sub(r"\s+", "", text).lower().replace("’", "'")


@cache
def rule_pathways() -> dict[str, str]:
    """The pathway of every pathway rule in rules.yaml."""
    folder = Path(os.environ.get("RULES_DIR", Path(__file__).resolve().parents[3] / "rules"))
    rules = yaml.safe_load((folder / "rules.yaml").read_text(encoding="utf-8"))["rules"]
    return {rule["id"]: rule["outcome"]["pathway"] for rule in rules if rule["type"] == "pathway"}


def allowed_pathways(determination: dict) -> set[str | None]:
    """The pathway given, and any pathway whose rule is still open."""
    open_rules = [r["ruleId"] for r in determination["requirements"] if r["status"] == "UNRESOLVED"]
    return {determination["pathway"]} | {rule_pathways()[id] for id in open_rules if id in rule_pathways()}


def check(claims: list[Claim], sources: list[Citation], pathways: set[str | None]) -> list[Claim]:
    """Returns the claims if every one passes, or raises Blocked with every problem found."""
    reasons = []
    if not claims:
        reasons.append("there is nothing to explain")
    for number, claim in enumerate(claims, 1):
        found = FORBIDDEN_PATTERN.search(claim.text)
        if found:
            reasons.append(f"claim {number} says \"{found.group(0)}\", which promises an outcome (Hard rule 4)")
        if not claim.citations:
            reasons.append(f"claim {number} has no citation (Hard rule 3)")
        for citation in claim.citations:
            if not any(citation.file == source.file and citation.page == source.page
                       and flat(citation.quote) in flat(source.quote) for source in sources):
                reasons.append(f"claim {number} cites {citation.file} page {citation.page}, which it was not given")
        for other, names in PATHWAY_NAMES.items():
            if other not in pathways and any(re.search(name, claim.text, re.IGNORECASE) for name in names):
                given = ", ".join(sorted(p for p in pathways if p)) or "no pathway"
                reasons.append(f"claim {number} names {other}, but the rules engine gave {given} (Hard rule 2)")
    if reasons:
        raise Blocked(reasons)
    return claims
