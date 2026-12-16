"""Explanations, and the safety check that blocks forbidden or uncited output. No paid API call."""

import json
from pathlib import Path
from types import SimpleNamespace

import pytest
import yaml
from fastapi.testclient import TestClient

from app import main
from app.explanation.explainers import ClaudeExplainer, TemplateExplainer, sources
from app.explanation.guard import Blocked, Citation, Claim, allowed_pathways, check

RULES = {r["id"]: r for r in yaml.safe_load((Path(__file__).parents[2] / "rules/rules.yaml").read_text(encoding="utf-8"))["rules"]}


def requirement(rule_id, status="APPLICABLE", met=None, waiting=()):
    rule = RULES[rule_id]
    return {"ruleId": rule_id, "status": status, "explanation": " ".join(rule["description"].split()),
            "citations": [{k: c[k] for k in ("file", "page", "clause", "quote")} for c in rule["citations"]],
            "met": met, "waitingFor": list(waiting)}


REGISTRATION = {"pathway": "REGISTRATION", "requirements": [
    requirement("PATH-REGISTRATION-TURNOVER"), requirement("DOC-REG-PHOTO"), requirement("DOC-REG-PHOTO-ID"),
    requirement("COND-REG-WATER", met="TRUE")]}
STATE_NOT_MET = {"pathway": "STATE_LICENCE", "requirements": [
    requirement("PATH-STATE-TURNOVER"), requirement("DOC-LIC-DECLARATION"),
    requirement("COND-LIC-RESIDENTIAL-ACCESS", met="FALSE")]}
UNCLEAR = {"pathway": "REGISTRATION", "requirements": [
    requirement("PATH-REGISTRATION-TURNOVER"), requirement("PATH-UNCLEAR-INTERSTATE-SUPPLY", status="UNRESOLVED")]}
WAITING = {"pathway": None, "requirements": [
    requirement("PATH-CENTRAL-TURNOVER", status="UNRESOLVED", waiting=["annual_turnover"])]}
TURNOVER = Citation("order-2026-03-13-turnover-threshold.pdf", 1, "Paragraph 3", "Turnover up to Rs. 1.5 crore")


def claim(text, *citations):
    return Claim(text, list(citations) or [TURNOVER])


# --- forbidden output is blocked ---

@pytest.mark.parametrize("text", [
    "Your application is approved.",
    "Approval is guaranteed for your business.",
    "You are compliant with every rule.",
    "Your kitchen is certified.",
    "You will definitely get the licence.",
    "Aapka licence approve ho jayega.",
    "Pakka mil jayega, chinta mat kijiye.",
    "Registration mil gaya samjhiye.",
    "Aap compliant hain.",
    "Hum guarantee dete hain.",
    "आपका लाइसेंस मंज़ूर हो जाएगा।",
    "यह पक्का मिलेगा।",
    "हम गारंटी देते हैं।",
    "आपका आवेदन अनुमोदित है।",
])
def test_words_that_promise_an_outcome_are_blocked(text):
    with pytest.raises(Blocked) as blocked:
        check([claim(text)], [TURNOVER], {"REGISTRATION"})
    assert "promises an outcome" in blocked.value.reasons[0]


@pytest.mark.parametrize("text", [
    "Aapke business ke liye Basic Registration lagega.",
    "Product approval from FSSAI headquarters is needed before applying.",
    "Licensing authority hi faisla karti hai.",
])
def test_plain_explanations_pass(text):
    assert check([claim(text)], [TURNOVER], {"REGISTRATION"})


def test_a_claim_without_a_citation_is_blocked():
    with pytest.raises(Blocked, match="no citation"):
        check([Claim("Turnover 1.5 crore tak registration hai.", [])], [TURNOVER], {"REGISTRATION"})


def test_a_citation_that_was_not_given_is_blocked():
    made_up = Citation("order-2026-03-13-turnover-threshold.pdf", 1, None, "Turnover up to Rs. 5 crore")
    other_page = Citation(TURNOVER.file, 2, None, TURNOVER.quote)
    for citation in (made_up, other_page):
        with pytest.raises(Blocked, match="which it was not given"):
            check([claim("Registration lagega.", citation)], [TURNOVER], {"REGISTRATION"})


@pytest.mark.parametrize("text", ["Aapko Central Licence lena hoga.", "आपको स्टेट लाइसेंस चाहिए।"])
def test_a_claim_with_another_pathway_than_the_rules_engine_gave_is_blocked(text):
    with pytest.raises(Blocked, match="Hard rule 2"):
        check([claim(text)], [TURNOVER], {"REGISTRATION"})


def test_an_open_higher_pathway_may_be_named_while_its_rule_is_unresolved():
    assert allowed_pathways(UNCLEAR) == {"REGISTRATION", "CENTRAL_LICENCE"}
    assert allowed_pathways(REGISTRATION) == {"REGISTRATION"}


def test_every_problem_is_reported_at_once():
    with pytest.raises(Blocked) as blocked:
        check([Claim("Approved! Central Licence pakka milega.", [])], [TURNOVER], {"REGISTRATION"})
    assert len(blocked.value.reasons) == 3


# --- the template explainer ---

@pytest.mark.parametrize("determination", [REGISTRATION, STATE_NOT_MET, UNCLEAR, WAITING], ids=["registration", "not met",
                                                                                                 "unclear", "waiting"])
@pytest.mark.parametrize("language", ["hinglish", "hi"])
def test_template_explanations_pass_the_check_in_both_languages(determination, language):
    claims = TemplateExplainer().explain(language, determination, [])
    assert claims and all(c.citations for c in claims)


def test_template_says_what_matters():
    texts = [c.text for c in TemplateExplainer().explain("hinglish", STATE_NOT_MET, [])]
    assert texts[0].startswith("Aapke business ke liye State Licence lagega.")
    assert any(t.startswith("Yeh shart abhi poori nahi hai:") for t in texts)
    assert any("authority se poochha jayega" in c.text for c in TemplateExplainer().explain("hinglish", UNCLEAR, []))
    assert TemplateExplainer().explain("hi", WAITING, [])[0].text.startswith("अभी पाथवे तय नहीं हुआ है")


# --- the Claude explainer, against a fake client ---

class FakeClient:
    def __init__(self, claims, stop_reason="end_turn"):
        self.claims, self.stop_reason, self.request = claims, stop_reason, None
        self.beta = SimpleNamespace(messages=SimpleNamespace(create=self.create))

    def create(self, **request):
        self.request = request
        return SimpleNamespace(stop_reason=self.stop_reason,
                               content=[SimpleNamespace(type="text", text=json.dumps({"claims": self.claims}))])


def test_claude_explanation_is_tied_to_numbered_sources():
    client = FakeClient([{"text": "Aapka turnover 1.5 crore tak hai, isliye Basic Registration lagega.", "sources": [1]}])

    claims = ClaudeExplainer(client).explain("hinglish", REGISTRATION, [])

    assert claims[0].citations == [sources(REGISTRATION, [])[0]]
    assert "[1] order-2026-03-13-turnover-threshold.pdf, page 1" in client.request["messages"][0]["content"]
    assert "Never say the business is approved" in client.request["system"]
    assert client.request["output_config"]["format"]["type"] == "json_schema"


@pytest.mark.parametrize("claims", [
    [{"text": "Aapka registration approve ho jayega.", "sources": [1]}],
    [{"text": "Basic Registration lagega.", "sources": []}],
    [{"text": "Basic Registration lagega.", "sources": [99]}],
    [{"text": "Central Licence lagega.", "sources": [1]}],
])
def test_claude_output_that_breaks_a_rule_is_blocked(claims):
    with pytest.raises(Blocked):
        ClaudeExplainer(FakeClient(claims)).explain("hinglish", REGISTRATION, [])


def test_claude_refusal_is_blocked_not_half_shown():
    with pytest.raises(Blocked):
        ClaudeExplainer(FakeClient([], stop_reason="refusal")).explain("hinglish", REGISTRATION, [])


# --- the endpoint ---

def test_explain_endpoint_returns_cited_claims(monkeypatch):
    monkeypatch.setattr(main, "explainer", TemplateExplainer())
    response = TestClient(main.app).post("/explain", json={"language": "hinglish", "determination": REGISTRATION, "passages": []})

    assert response.status_code == 200
    body = response.json()
    assert body["claims"][0]["citations"][0]["file"] == "order-2026-03-13-turnover-threshold.pdf"
    assert body["model"] == {"provider": "template", "name": "template-v1"}


def test_explain_endpoint_never_returns_blocked_text(monkeypatch):
    bad = FakeClient([{"text": "Aapka licence pakka mil jayega.", "sources": [1]}])
    monkeypatch.setattr(main, "explainer", ClaudeExplainer(bad))
    response = TestClient(main.app).post("/explain", json={"language": "hinglish", "determination": REGISTRATION, "passages": []})

    assert response.status_code == 422
    assert response.json()["message"] == "The explanation was blocked by the safety check"
    assert "pakka mil" not in json.dumps(response.json()["message"])


def test_no_rule_description_trips_the_check():
    """The template copies rule descriptions into its sentences, so none of them may promise an outcome."""
    from app.explanation.guard import FORBIDDEN_PATTERN
    assert [id for id, rule in RULES.items() if FORBIDDEN_PATTERN.search(rule["description"])] == []
