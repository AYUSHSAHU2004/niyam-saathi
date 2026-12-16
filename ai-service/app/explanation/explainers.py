"""Explanations of a finished determination, chosen with EXPLAINER. The rules engine has already decided every status: an
explainer only puts it into simple words. Every result goes through guard.check before it is returned.

- template: fixed sentences in Hindi or Hinglish built from the determination. No model.
- claude: Claude writes the sentences, each tied to numbered sources from the determination and retrieval.
"""

import json
import os

from .guard import Citation, Claim, allowed_pathways, check

PATHWAYS = {
    "hinglish": {"REGISTRATION": "Basic Registration", "STATE_LICENCE": "State Licence", "CENTRAL_LICENCE": "Central Licence"},
    "hi": {"REGISTRATION": "बेसिक रजिस्ट्रेशन", "STATE_LICENCE": "स्टेट लाइसेंस", "CENTRAL_LICENCE": "सेंट्रल लाइसेंस"},
}
TEXTS = {
    "hinglish": {
        "pathway": "Aapke business ke liye {name} lagega. Wajah: {why}",
        "no_pathway": "Abhi pathway tay nahi hua hai, kyunki kuch jaankari baaki hai: {why}",
        "unclear": "Official niyam is baat ko saaf nahi karte, isliye yeh sawal authority se poochha jayega: {why}",
        "not_met": "Yeh shart abhi poori nahi hai: {why}",
        "document": "Zaroori document: {why}",
    },
    "hi": {
        "pathway": "आपके बिज़नेस के लिए {name} लगेगा। वजह: {why}",
        "no_pathway": "अभी पाथवे तय नहीं हुआ है, क्योंकि कुछ जानकारी बाकी है: {why}",
        "unclear": "आधिकारिक नियम यह बात साफ़ नहीं करते, इसलिए यह सवाल अथॉरिटी से पूछा जाएगा: {why}",
        "not_met": "यह शर्त अभी पूरी नहीं है: {why}",
        "document": "ज़रूरी दस्तावेज़: {why}",
    },
}
MODEL = os.environ.get("CLAUDE_MODEL", "claude-opus-5-5")


def citations_of(requirement: dict) -> list[Citation]:
    return [Citation(c["file"], c["page"], c.get("clause"), c["quote"]) for c in requirement["citations"]]


def sources(determination: dict, passages: list[dict]) -> list[Citation]:
    """Everything an explanation may cite: the rules' own citations, then the retrieved passages."""
    found = [c for requirement in determination["requirements"] for c in citations_of(requirement)]
    found += [Citation(p["file"], p["page"], p.get("clause"), p["text"]) for p in passages]
    return list(dict.fromkeys(found))


class TemplateExplainer:
    name = "template-v1"

    def explain(self, language: str, determination: dict, passages: list[dict]) -> list[Claim]:
        texts = TEXTS[language]
        requirements = determination["requirements"]
        pathway = determination["pathway"]
        claims = []

        if pathway:
            chosen = next(r for r in requirements if r["ruleId"].startswith("PATH-") and r["status"] == "APPLICABLE")
            claims.append(Claim(texts["pathway"].format(name=PATHWAYS[language][pathway], why=chosen["explanation"]),
                                citations_of(chosen)[:1]))
        else:
            waiting = next((r for r in requirements if r["status"] == "UNRESOLVED" and r["waitingFor"]), None)
            if waiting:
                claims.append(Claim(texts["no_pathway"].format(why=waiting["explanation"]), citations_of(waiting)[:1]))

        for requirement in requirements:
            unclear = requirement["status"] == "UNRESOLVED" and not requirement["waitingFor"]
            if unclear:
                claims.append(Claim(texts["unclear"].format(why=requirement["explanation"]), citations_of(requirement)[:1]))
            elif requirement["met"] == "FALSE":
                claims.append(Claim(texts["not_met"].format(why=requirement["explanation"]), citations_of(requirement)[:1]))
            elif requirement["ruleId"].startswith("DOC-") and requirement["status"] == "APPLICABLE":
                claims.append(Claim(texts["document"].format(why=requirement["explanation"]), citations_of(requirement)[:1]))
        return check(claims, sources(determination, passages), allowed_pathways(determination))


INSTRUCTIONS = """You explain an FSSAI registration result to the owner of a small Indian food business, in simple {language}.
The result was decided by fixed rules. Do not change it, add to it or judge it: only explain it.

- Write short, plain sentences. Explain official terms the first time.
- Every claim must cite at least one numbered source that supports it.
- Never say the business is approved, compliant or certified, and never promise or guarantee any outcome. The licensing
  authority decides.
- Name only the pathway in the result. If there is no pathway yet, say what is still needed."""
LANGUAGE_NAMES = {"hinglish": "Hinglish (Hindi written in Roman letters)", "hi": "Hindi in Devanagari"}
SCHEMA = {
    "type": "object",
    "properties": {"claims": {"type": "array", "items": {
        "type": "object",
        "properties": {"text": {"type": "string"}, "sources": {"type": "array", "items": {"type": "integer"}}},
        "required": ["text", "sources"], "additionalProperties": False}}},
    "required": ["claims"], "additionalProperties": False,
}


class ClaudeExplainer:
    def __init__(self, client=None):
        import anthropic  # only needed when this explainer is chosen

        self._client = client or anthropic.Anthropic()
        self.name = MODEL

    def explain(self, language: str, determination: dict, passages: list[dict]) -> list[Claim]:
        allowed = sources(determination, passages)
        numbered = "\n".join(f"[{n}] {s.file}, page {s.page}: {s.quote}" for n, s in enumerate(allowed, 1))
        result = {"pathway": determination["pathway"],
                  "requirements": [{key: r[key] for key in ("ruleId", "status", "explanation", "met", "waitingFor")}
                                   for r in determination["requirements"] if r["status"] != "INAPPLICABLE"]}
        response = self._client.beta.messages.create(
            model=MODEL,
            max_tokens=16000,
            output_config={"effort": "low", "format": {"type": "json_schema", "schema": SCHEMA}},
            betas=["server-side-fallback-2026-07-01"],
            fallbacks="default",
            system=INSTRUCTIONS.format(language=LANGUAGE_NAMES[language]),
            messages=[{"role": "user", "content": f"Result:\n{json.dumps(result, ensure_ascii=False)}\n\nSources:\n{numbered}"}],
        )
        if response.stop_reason != "end_turn":
            return check([], allowed, allowed_pathways(determination))  # refused or cut off: blocked, never half-shown
        answer = json.loads(next(block.text for block in response.content if block.type == "text"))
        claims = [Claim(c["text"], [allowed[n - 1] for n in c["sources"] if 1 <= n <= len(allowed)]) for c in answer["claims"]]
        return check(claims, allowed, allowed_pathways(determination))
