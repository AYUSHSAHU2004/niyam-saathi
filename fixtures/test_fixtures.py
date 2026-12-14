"""Format checks on the golden profiles. Run from the project folder: pytest fixtures

These do not check whether the expected answers are right. That is the reviewer's job,
and from Phase 7 the rules engine is tested against the VERIFIED ones.
The unseen folder is left out on purpose.
"""

import json
from pathlib import Path

import pytest
import yaml

ROOT = Path(__file__).parent.parent
SPEC = yaml.safe_load((ROOT / "rules/rules.yaml").read_text(encoding="utf-8"))
RULES = {r["id"]: r for r in SPEC["rules"]}
FIELDS = {f["name"]: f for f in yaml.safe_load((ROOT / "rules/fields.yaml").read_text(encoding="utf-8"))["fields"]}
GOLDEN = sorted((ROOT / "fixtures/golden").glob("*.json"))
EACH_FILE = pytest.mark.parametrize("path", GOLDEN, ids=lambda p: p.stem)


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def check_value(name, value):
    field = FIELDS[name]
    if field["type"] == "boolean":
        assert isinstance(value, bool), name
    elif field["type"] == "number":
        assert isinstance(value, int) and not isinstance(value, bool) and value >= 0, name
    elif field["type"] == "list":
        assert value and set(value) <= set(field["values"]), name
    else:
        assert value in field["values"], name


def check_expected(expected, documents_provided):
    requirements = expected["requirements"]
    assert set(requirements) == {"APPLICABLE", "CONDITIONAL", "UNRESOLVED"}
    listed = [rule for rules in requirements.values() for rule in rules]
    assert len(listed) == len(set(listed)) and set(listed) <= set(RULES)
    assert all(RULES[r]["outcome"]["status"] == "CONDITIONAL" for r in requirements["CONDITIONAL"])

    pathway = expected["pathway"]
    assert pathway is None or pathway in SPEC["pathwayOrder"]
    if pathway is None:
        assert all(RULES[r]["type"] in {"escalate", "pathway"} for r in listed)
        assert not any(expected["checklist"].values())
    else:
        assert any(RULES[r]["outcome"].get("pathway") == pathway for r in requirements["APPLICABLE"])

    checklist = expected["checklist"]
    assert set(checklist) == {"have", "missing", "conditional"}
    in_checklist = [d for documents in checklist.values() for d in documents]
    assert len(in_checklist) == len(set(in_checklist)) and set(in_checklist) <= set(SPEC["documents"])
    assert set(checklist["have"]) <= set(documents_provided)
    assert not set(checklist["missing"] + checklist["conditional"]) & set(documents_provided)

    for issue in expected["issues"]:
        assert issue["type"] in {"missing", "conflict", "ambiguous", "not_met"} and issue["field"] in FIELDS
    for escalation in expected["escalations"]:
        assert escalation["reason"] in {"OUT_OF_SCOPE", "RULE_UNRESOLVED", "STILL_OPEN_AFTER_TWO_ASKS"}
        assert escalation.get("ruleId") in RULES or escalation.get("field") in FIELDS

    assert expected["nextStep"] in {"ASK", "DRAFT", "ESCALATE"}
    assert (expected["nextStep"] == "ESCALATE") == bool(expected["escalations"])
    if expected["nextStep"] == "DRAFT":
        assert pathway and all(issue["type"] == "not_met" for issue in expected["issues"])
    if expected["nextStep"] == "ASK":
        assert any(issue["type"] != "not_met" for issue in expected["issues"])


def check_fixture(path):
    fixture = load(path)
    assert fixture["id"] == path.stem
    assert fixture["labelStatus"] in {"DRAFT", "VERIFIED"}
    assert bool(fixture.get("labelNote")) == (fixture["labelStatus"] == "DRAFT")
    assert fixture["covers"] and fixture["story"] and fixture["why"]
    assert set(fixture["documentsProvided"]) <= set(SPEC["documents"])
    for name, value in fixture["facts"].items():
        check_value(name, value)
    for issue in fixture["openIssues"]:
        assert issue["type"] in {"conflict", "ambiguous"} and issue["timesAsked"] >= 0
        assert issue["field"] in FIELDS and issue["field"] not in fixture["facts"]
        for option in issue.get("values", []):
            check_value(issue["field"], option["value"])
    check_expected(fixture["expected"], fixture["documentsProvided"])
    if "change" in fixture:
        check_value(fixture["change"]["field"], fixture["change"]["value"])
        check_expected(fixture["change"]["expected"], fixture["documentsProvided"])
    if fixture["labelStatus"] == "VERIFIED":
        answers = [fixture["expected"]] + ([fixture["change"]["expected"]] if "change" in fixture else [])
        used = {rule for e in answers for rules in e["requirements"].values() for rule in rules}
        assert all(RULES[r].get("review", {}).get("status") != "NEEDS_REVIEW" for r in used)


@EACH_FILE
def test_golden_profile_format(path):
    check_fixture(path)


def test_golden_set_covers_every_demo_case_and_topic():
    covered = {topic for path in GOLDEN for topic in load(path)["covers"]}
    assert {f"demo-{letter}" for letter in "abcde"} <= covered
    assert {"normal", "threshold", "mixed-activities", "inter-state", "missing-document", "conflict"} <= covered
