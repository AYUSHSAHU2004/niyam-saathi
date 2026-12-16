"""Fact extraction. No paid API call: the Claude extractor runs against a fake client."""

import json
from pathlib import Path
from types import SimpleNamespace

import pytest
from fastapi.testclient import TestClient

from app import main
from app.extraction import amounts
from app.extraction.claude_extractor import ClaudeExtractor, schema
from app.extraction.facts import checked, fields, mask
from app.extraction.rules_extractor import RulesExtractor

UTTERANCES = json.loads((Path(__file__).parents[2] / "eval/extraction_utterances.json").read_text(encoding="utf-8"))["utterances"]
ALL = list(fields())


# --- amounts ---

@pytest.mark.parametrize("said, rupees", [
    ("8 lakh", 800_000), ("1.2 crore", 12_000_000), ("80 lac", 8_000_000), ("50 cr", 500_000_000),
    ("dedh crore", 15_000_000), ("डेढ़ करोड़", 15_000_000), ("साढ़े तीन लाख", 350_000), ("paune do crore", 17_500_000),
    ("sava do lakh", 225_000), ("5 crore 20 lakh", 52_000_000), ("do lakh aur pachaas hazaar", 250_000),
    ("Rs. 1,20,00,000", 12_000_000), ("15000000", 15_000_000),
])
def test_reads_indian_amounts_in_rupees(said, rupees):
    assert amounts.find(f"turnover {said} hai")[0][0] == rupees


def test_digits_inside_an_id_are_not_an_amount():
    assert amounts.find("PAN ABCDE1234F hai") == []


# --- the 20 code-mixed utterances ---

@pytest.mark.parametrize("utterance", UTTERANCES, ids=lambda u: u["id"])
def test_rules_extractor_finds_exactly_the_stated_facts(utterance):
    facts = RulesExtractor().extract(utterance["text"], ALL)

    assert {f.field: f.value for f in facts if f.value is not None} == utterance["expected"]
    for fact in facts:
        if fact.value is None:
            assert fact.confidence is None and fact.evidence_quote is None
        else:
            assert fact.evidence_quote.lower() in utterance["text"].lower() and 0 <= fact.confidence <= 1


def test_utterances_cover_every_language_and_some_say_nothing():
    assert len(UTTERANCES) >= 20 and {u["language"] for u in UTTERANCES} == {"en", "hinglish", "hi"}
    assert any(not u["expected"] for u in UTTERANCES)


# --- checks that every answer goes through ---

def test_a_value_without_its_words_in_the_transcript_is_dropped():
    field = fields()["annual_turnover"]
    transcript = "Turnover 8 lakh hai."
    assert checked(field, 800_000, 0.9, "8 lakh", transcript).value == 800_000
    assert checked(field, 900_000, 0.9, "9 lakh", transcript).value is None  # made-up quote
    assert checked(field, 800_000, 0.9, None, transcript).value is None
    assert checked(field, 9_999, 0.9, "8 lakh", transcript).value == 800_000  # the user's words win over bad arithmetic


@pytest.mark.parametrize("name, value", [
    ("has_pan", "yes"), ("annual_turnover", -5), ("annual_turnover", 1.5), ("legal_form", "club"),
    ("activities", ["astrology"]), ("activities", []), ("has_pan", 1)])
def test_a_value_that_does_not_fit_the_field_is_dropped(name, value):
    assert checked(fields()[name], value, 0.9, "PAN", "PAN").value is None


def test_quotes_never_carry_id_numbers():
    assert mask("PAN ABCDE1234F, Aadhaar 1234 5678 9012") == "PAN [ID removed], Aadhaar [ID removed]"
    assert mask("PAN:AAAAAO00OA") == "PAN:[ID removed]"  # as OCR reads it


def test_pathway_is_not_a_field_anyone_can_extract():
    assert "pathway" not in fields()


# --- Claude extractor, against a fake client ---

class FakeClient:
    def __init__(self, answer, stop_reason="end_turn"):
        self.answer, self.stop_reason, self.request = answer, stop_reason, None
        self.beta = SimpleNamespace(messages=SimpleNamespace(create=self.create))

    def create(self, **request):
        self.request = request
        return SimpleNamespace(stop_reason=self.stop_reason,
                               content=[SimpleNamespace(type="text", text=json.dumps(self.answer))])


def answer(**facts):
    empty = {"value": None, "confidence": None, "evidenceQuote": None}
    return {name: facts.get(name, empty) for name in ["annual_turnover", "activities", "has_pan"]}


def test_claude_extractor_asks_for_a_strict_schema_and_checks_the_answer():
    client = FakeClient(answer(
        annual_turnover={"value": 800_000, "confidence": 0.95, "evidenceQuote": "8 lakh"},
        activities={"value": ["general_manufacturing"], "confidence": 0.9, "evidenceQuote": "namkeen banata hoon"},
        has_pan={"value": True, "confidence": 0.7, "evidenceQuote": "PAN hai"}))  # never said
    facts = ClaudeExtractor(client).extract("Main namkeen banata hoon, turnover 8 lakh.", ["annual_turnover", "activities", "has_pan"])

    assert [(f.field, f.value) for f in facts] == [("annual_turnover", 800_000), ("activities", ["general_manufacturing"]),
                                                   ("has_pan", None)]
    request = client.request
    assert request["model"] == "claude-opus-5-5"
    assert request["output_config"]["format"]["type"] == "json_schema"
    assert request["output_config"]["format"]["schema"]["additionalProperties"] is False
    assert request["messages"] == [{"role": "user", "content": "Main namkeen banata hoon, turnover 8 lakh."}]
    assert "Never guess" in request["system"]


@pytest.mark.parametrize("stop_reason", ["refusal", "max_tokens"])
def test_claude_extractor_says_nothing_when_it_was_refused_or_cut_off(stop_reason):
    facts = ClaudeExtractor(FakeClient({}, stop_reason)).extract("Turnover 8 lakh", ["annual_turnover"])
    assert facts[0].value is None


def test_schema_allows_only_the_values_in_fields_yaml():
    field_schema = schema([fields()["legal_form"]])["properties"]["legal_form"]["properties"]["value"]
    assert set(field_schema["enum"]) == set(fields()["legal_form"].values) | {None}


# --- the endpoint ---

def test_extract_facts_endpoint_follows_the_contract(monkeypatch):
    monkeypatch.setattr(main, "extractor", RulesExtractor())
    client = TestClient(main.app)

    response = client.post("/extract-facts", json={"text": "Turnover 1.8 crore hai", "fields": ["annual_turnover", "has_pan"]})
    assert response.status_code == 200
    body = response.json()
    assert body["facts"] == [
        {"field": "annual_turnover", "value": 18_000_000, "confidence": 0.9, "evidenceQuote": "Turnover 1.8 crore hai"},
        {"field": "has_pan", "value": None, "confidence": None, "evidenceQuote": None}]
    assert body["model"] == {"provider": "rules", "name": "rules-v1"}
    assert client.post("/extract-facts", json={"text": "x", "fields": ["pathway"]}).status_code == 422
