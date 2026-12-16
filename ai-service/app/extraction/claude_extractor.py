"""Fact extraction with Claude, through the official Anthropic SDK and a strict JSON schema built from fields.yaml.

Claude only reads facts out of what was said. It never sees the rules and never decides a pathway (Hard rule 2). Every
answer still goes through facts.checked, so a value whose quote is not in the transcript is dropped.
"""

import json
import os

from .facts import Fact, Field, checked, fields

MODEL = os.environ.get("CLAUDE_MODEL", "claude-opus-5-5")

INSTRUCTIONS = """You read what the owner of a small Indian food business said, in Hindi, Hinglish or English, and fill in facts
about the business for an FSSAI registration assistant.

For each field:
- value: only if the words clearly state it. If it was not said, or it is unclear, use null. Never guess or infer.
- evidenceQuote: the exact words from the text that state it, copied character for character. Null when value is null.
- confidence: from 0 to 1, how sure you are that the words state this value.

Amounts are in rupees per year: "8 lakh" is 800000, "1.2 crore" is 12000000, "dedh crore" is 15000000.
An activity counts only if the owner does it. Selling sweets is not making sweets.
Do not copy ID numbers such as PAN or Aadhaar into a quote."""


def value_schema(field: Field) -> dict:
    if field.type == "boolean":
        return {"type": ["boolean", "null"]}
    if field.type == "number":
        return {"type": ["integer", "null"]}
    if field.type == "enum":
        return {"type": ["string", "null"], "enum": [*field.values, None]}
    return {"type": ["array", "null"], "items": {"type": "string", "enum": list(field.values)}}


def schema(wanted: list[Field]) -> dict:
    return {
        "type": "object",
        "properties": {field.name: {
            "type": "object",
            "properties": {"value": value_schema(field), "confidence": {"type": ["number", "null"]},
                           "evidenceQuote": {"type": ["string", "null"]}},
            "required": ["value", "confidence", "evidenceQuote"],
            "additionalProperties": False,
        } for field in wanted},
        "required": [field.name for field in wanted],
        "additionalProperties": False,
    }


def describe(wanted: list[Field]) -> str:
    lines = []
    for field in wanted:
        options = "; ".join(f"{key} = {name}" for key, name in field.values.items())
        lines.append(f"- {field.name} ({field.type}): {field.question}" + (f" Values: {options}" if options else ""))
    return "Fields:\n" + "\n".join(lines)


class ClaudeExtractor:
    def __init__(self, client=None):
        import anthropic  # only needed when this extractor is chosen

        self._client = client or anthropic.Anthropic()
        self.name = MODEL

    def extract(self, text: str, wanted: list[str]) -> list[Fact]:
        catalogue = fields()
        requested = [catalogue[name] for name in wanted]
        response = self._client.beta.messages.create(
            model=MODEL,
            max_tokens=16000,
            # Extraction is simple, so low effort keeps the voice loop quick
            output_config={"effort": "low", "format": {"type": "json_schema", "schema": schema(requested)}},
            # On a policy decline, the API re-runs the request on a fallback model it chooses
            betas=["server-side-fallback-2026-07-01"],
            fallbacks="default",
            system=INSTRUCTIONS + "\n\n" + describe(requested),
            messages=[{"role": "user", "content": text}],
        )
        if response.stop_reason != "end_turn":
            return [Fact.unknown(name) for name in wanted]  # refused or cut off: say nothing rather than guess
        answer = json.loads(next(block.text for block in response.content if block.type == "text"))
        return [checked(catalogue[name], answer[name]["value"], answer[name]["confidence"], answer[name]["evidenceQuote"], text)
                for name in wanted]
