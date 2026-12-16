"""Turns spoken Indian amounts into rupees: "1.2 crore", "80 lakh", "dedh crore", "डेढ़ करोड़", "1,20,00,000"."""

import re

UNITS = {
    "crore": 10_000_000, "cr": 10_000_000, "karod": 10_000_000, "करोड़": 10_000_000, "करोड": 10_000_000,
    "lakh": 100_000, "lac": 100_000, "lakhs": 100_000, "lacs": 100_000, "laakh": 100_000, "लाख": 100_000,
    "hazaar": 1_000, "hazar": 1_000, "thousand": 1_000, "हज़ार": 1_000, "हजार": 1_000,
}
# Number words that come before a unit, as in "dedh crore" or "साढ़े तीन लाख"
WORDS = {
    "ek": 1, "do": 2, "teen": 3, "char": 4, "chaar": 4, "paanch": 5, "panch": 5, "chhe": 6, "saat": 7, "aath": 8,
    "nau": 9, "das": 10, "bees": 20, "pachaas": 50, "pachas": 50,
    "एक": 1, "दो": 2, "तीन": 3, "चार": 4, "पांच": 5, "पाँच": 5, "छह": 6, "सात": 7, "आठ": 8, "नौ": 9, "दस": 10,
    "बीस": 20, "पचास": 50,
    "dedh": 1.5, "derh": 1.5, "डेढ़": 1.5, "dhai": 2.5, "dhaai": 2.5, "ढाई": 2.5,
}
# "saadhe teen" is 3.5, "sava do" is 2.25, "paune do" is 1.75
STEPS = {"saadhe": 0.5, "sadhe": 0.5, "साढ़े": 0.5, "sava": 0.25, "savaa": 0.25, "सवा": 0.25,
         "paune": -0.25, "पौने": -0.25}

NUMBER = r"\d+(?:\.\d+)?"
UNIT = "|".join(sorted(map(re.escape, UNITS), key=len, reverse=True))
WORD = "|".join(sorted(map(re.escape, WORDS), key=len, reverse=True))
STEP = "|".join(sorted(map(re.escape, STEPS), key=len, reverse=True))
SPOKEN = re.compile(rf"(?:(?P<step>{STEP})\s+)?(?P<number>{NUMBER}|{WORD})\s*(?P<unit>{UNIT})(?![a-z])", re.IGNORECASE)
WRITTEN = re.compile(r"(?:rs\.?|₹|inr)?\s*(?<![A-Za-z\d])(?P<digits>\d{1,3}(?:,\d{2,3})+|\d{4,})(?![\d.,A-Za-z])", re.IGNORECASE)
JOIN = re.compile(r"^\s*(?:aur|and|और)?\s*$", re.IGNORECASE)


def lookup(table: dict, word: str):
    """Roman words in any case; Devanagari words as written."""
    return table[word.lower()] if word.lower() in table else table[word]


def find(text: str) -> list[tuple[int, str]]:
    """Every amount in the text, as (rupees, the words that say it), in order."""
    found: list[tuple[int, int, int, str, int]] = []  # start, end, rupees, words, smallest unit
    for match in SPOKEN.finditer(text):
        word = match.group("number")
        number = float(word) if word[0].isdigit() else lookup(WORDS, word)
        if match.group("step"):
            number += lookup(STEPS, match.group("step"))
        unit = lookup(UNITS, match.group("unit"))
        previous = found[-1] if found else None
        # "5 crore 20 lakh" or "do lakh pachaas hazaar" is one amount
        if previous and previous[4] > unit and JOIN.match(text[previous[1]:match.start()]):
            found[-1] = (previous[0], match.end(), previous[2] + round(number * unit), text[previous[0]:match.end()], unit)
        else:
            found.append((match.start(), match.end(), round(number * unit), match.group(0), unit))
    for match in WRITTEN.finditer(text):
        if not any(start <= match.start() < end for start, end, *_ in found):
            found.append((match.start(), match.end(), int(match.group("digits").replace(",", "")), match.group(0).strip(), 1))
    return [(rupees, words) for _, _, rupees, words, _ in sorted(found)]
