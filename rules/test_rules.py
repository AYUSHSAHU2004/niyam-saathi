"""Checks on the rules spec. Run from the project folder: pytest rules

The evaluator here is a small reference copy of the semantics described in
rules.yaml, used to sanity-check the spec. The real engine is built in Phase 7.
"""

import json
import re
from pathlib import Path

import pytest
import yaml

ROOT = Path(__file__).parent.parent
SPEC = yaml.safe_load((ROOT / "rules/rules.yaml").read_text(encoding="utf-8"))
FIELD_SPEC = yaml.safe_load((ROOT / "rules/fields.yaml").read_text(encoding="utf-8"))
MANIFEST = {d["file"]: d for d in json.loads((ROOT / "corpus/manifest.json").read_text(encoding="utf-8"))["documents"]}
REVIEW = (ROOT / "rules/REVIEW.md").read_text(encoding="utf-8")

RULES = SPEC["rules"]
FIELDS = {f["name"]: f for f in FIELD_SPEC["fields"]}
DERIVED = {f["name"]: f for f in FIELD_SPEC["derivedFields"]}
STATUSES = {"APPLICABLE", "CONDITIONAL", "INAPPLICABLE", "UNRESOLVED"}
EACH_RULE = pytest.mark.parametrize("rule", RULES, ids=lambda r: r["id"])
EACH_FIELD = pytest.mark.parametrize("field", FIELDS.values(), ids=lambda f: f["name"])


def leaves(node):
    if "field" in node:
        return [node]
    children = node.get("all") or node.get("any") or [node["not"]]
    return [leaf for child in children for leaf in leaves(child)]


def rule_leaves(rule):
    return leaves(rule["condition"]) + (leaves(rule["metWhen"]) if "metWhen" in rule else [])


# --- Shape of the spec ---

def test_rule_ids_are_unique():
    ids = [r["id"] for r in RULES]
    assert len(ids) == len(set(ids))


@EACH_RULE
def test_rule_is_complete(rule):
    assert rule["type"] in {"escalate", "pathway", "document", "condition"}
    assert rule["description"]
    assert rule["outcome"]["status"] in STATUSES
    assert rule["citations"]
    assert set(rule["requiredDocuments"]) <= set(SPEC["documents"])
    assert ("pathway" in rule["outcome"]) == (rule["type"] == "pathway")
    assert rule["outcome"].get("pathway", "REGISTRATION") in SPEC["pathwayOrder"]
    assert ("appliesWhen" in rule) == (rule["outcome"]["status"] == "CONDITIONAL")
    assert ("questionForAuthority" in rule) == (rule["outcome"]["status"] == "UNRESOLVED")
    assert ("metWhen" in rule) == (rule["type"] == "condition")


@EACH_RULE
def test_rule_uses_known_fields_and_values(rule):
    for leaf in rule_leaves(rule):
        field = FIELDS.get(leaf["field"]) or DERIVED[leaf["field"]]
        values = leaf["value"] if isinstance(leaf["value"], list) else [leaf["value"]]
        if field["type"] == "boolean":
            assert leaf["op"] == "eq" and all(isinstance(v, bool) for v in values)
        elif field["type"] == "number":
            assert leaf["op"] in {"gt", "lte"}
        elif field["type"] == "list":
            assert leaf["op"] in {"contains_any", "contains_only"} and set(values) <= set(field["values"])
        else:
            assert leaf["op"] in {"eq", "in"} and set(values) <= set(field["values"])


def test_pathway_rules_do_not_depend_on_the_pathway():
    for rule in RULES:
        if rule["type"] in {"escalate", "pathway"}:
            assert all(leaf["field"] != "pathway" for leaf in rule_leaves(rule))


@EACH_FIELD
def test_field_is_complete_and_used(field):
    assert field["type"] in {"boolean", "number", "enum", "list"}
    assert isinstance(field["critical"], bool)
    assert field["whyItMatters"]
    assert set(field["question"]) == {"en", "hi", "hinglish"}
    assert re.search(r"[ऀ-ॿ]", field["question"]["hi"])
    assert field["question"]["hinglish"].isascii()
    for name in field.get("values", {}).values():
        assert set(name) == {"en", "hi", "hinglish"}
        assert re.search(r"[ऀ-ॿ]", name["hi"])
        assert name["hinglish"].isascii()
    assert any(leaf["field"] == field["name"] for rule in RULES for leaf in rule_leaves(rule))


def test_every_document_is_used_and_named_in_both_languages():
    used = {d for rule in RULES for d in rule["requiredDocuments"]}
    assert used == set(SPEC["documents"])
    assert all(set(name) == {"en", "hi"} for name in SPEC["documents"].values())


def test_fields_that_decide_the_pathway_are_critical():
    for rule in RULES:
        if rule["type"] in {"escalate", "pathway"}:
            assert all(FIELDS[leaf["field"]]["critical"] for leaf in rule_leaves(rule))


def test_review_items_match_review_file():
    in_rules = {r["review"]["item"] for r in RULES if "review" in r}
    in_file = {int(n) for n in re.findall(r"^## (\d+)\.", REVIEW, re.M)}
    assert in_rules == in_file
    for rule in RULES:
        if "review" in rule:
            assert rule["review"]["status"] in {"NEEDS_REVIEW", "REVIEWED"}
            assert rule["id"] in REVIEW


# --- Citations ---

def flat(text):
    """Ignore spacing, case and curly quotes, which vary between extractions."""
    return re.sub(r"\s+", "", text).lower().replace("’", "'").replace("（", "(").replace("）", ")")


@EACH_RULE
def test_citations_are_current_and_the_quote_is_on_the_page(rule):
    for cite in rule["citations"]:
        assert set(cite) == {"file", "page", "clause", "quote"}
        document = MANIFEST[cite["file"]]
        assert document["status"] != "SUPERSEDED"
        assert cite["page"] not in document.get("supersededPages", [])
        assert cite["clause"]
        pages = json.loads((ROOT / "corpus/text" / f"{Path(cite['file']).stem}.json").read_text(encoding="utf-8"))["pages"]
        assert flat(cite["quote"]) in flat(pages[cite["page"] - 1]["text"]), cite


# --- Behaviour of the spec ---

def evaluate(node, facts):
    """Return True, False or None (unknown)."""
    if "all" in node:
        results = [evaluate(n, facts) for n in node["all"]]
        return False if False in results else None if None in results else True
    if "any" in node:
        results = [evaluate(n, facts) for n in node["any"]]
        return True if True in results else None if None in results else False
    if "not" in node:
        result = evaluate(node["not"], facts)
        return None if result is None else not result
    actual, value = facts.get(node["field"]), node["value"]
    if actual is None:
        return None
    return {
        "eq": lambda: actual == value,
        "in": lambda: actual in value,
        "gt": lambda: actual > value,
        "lte": lambda: actual <= value,
        "contains_any": lambda: bool(set(actual) & set(value)),
        "contains_only": lambda: set(actual) <= set(value),
    }[node["op"]]()


def open_rules(facts):
    """Pathway rules that apply but that the sources do not settle."""
    return {r["id"] for r in RULES
            if r["type"] == "pathway" and r["outcome"]["status"] == "UNRESOLVED" and evaluate(r["condition"], facts)}


def decide(facts):
    """Return a pathway, ESCALATE when there is none to give, or ASK when a fact that matters is missing."""
    escalations = [evaluate(r["condition"], facts) for r in RULES if r["type"] == "escalate"]
    if True in escalations:
        return "ESCALATE"
    if None in escalations:
        return "ASK"
    for pathway in SPEC["pathwayOrder"]:
        rules = [r for r in RULES if r["type"] == "pathway" and r["outcome"]["pathway"] == pathway]
        results = [(evaluate(r["condition"], facts), r["outcome"]["status"]) for r in rules]
        if (True, "APPLICABLE") in results:
            return pathway
        if any(result is None for result, _ in results):
            return "ASK"
    return "ESCALATE" if open_rules(facts) else "ASK"


def documents(facts):
    facts = {**facts, "pathway": decide(facts)}
    return {d for r in RULES if r["type"] == "document" and evaluate(r["condition"], facts) for d in r["requiredDocuments"]}


BASE = {
    "has_existing_fssai_licence": False,
    "activities": ["general_manufacturing"],
    "annual_turnover": 1_000_000,
    "special_products": ["none"],
    "sells_on_own_platform": False,
    "premises_in_multiple_states": False,
    "supplies_other_states": False,
    "premises_location": "ordinary",
}


@pytest.mark.parametrize("change, expected", [
    ({}, "REGISTRATION"),
    ({"annual_turnover": 15_000_000}, "REGISTRATION"),
    ({"annual_turnover": 15_000_001}, "STATE_LICENCE"),
    ({"annual_turnover": 500_000_000}, "STATE_LICENCE"),
    ({"annual_turnover": 500_000_001}, "CENTRAL_LICENCE"),
    ({"activities": ["catering"]}, "STATE_LICENCE"),
    ({"activities": ["catering"], "annual_turnover": 500_000_001}, "CENTRAL_LICENCE"),
    ({"activities": ["grain_milling"]}, "STATE_LICENCE"),
    ({"activities": ["repacking"]}, "REGISTRATION"),
    ({"activities": ["grain_milling"], "annual_turnover": 500_000_001}, "STATE_LICENCE"),
    ({"activities": ["dairy"]}, "REGISTRATION"),
    ({"activities": ["import"]}, "CENTRAL_LICENCE"),
    ({"special_products": ["health_supplement"]}, "CENTRAL_LICENCE"),
    ({"special_products": ["packaged_drinking_water"]}, "REGISTRATION"),
    ({"sells_on_own_platform": True}, "CENTRAL_LICENCE"),
    ({"premises_in_multiple_states": True}, "CENTRAL_LICENCE"),
    ({"supplies_other_states": True}, "REGISTRATION"),
    ({"supplies_other_states": None}, "ASK"),
    ({"activities": ["canteen"], "annual_turnover": 20_000_000}, "STATE_LICENCE"),
    ({"activities": ["canteen"], "annual_turnover": 500_000_001}, "ESCALATE"),
    ({"activities": ["food_vending"], "registered_street_vendor": False, "annual_turnover": 500_000_001}, "ESCALATE"),
    ({"activities": ["canteen", "retail"], "annual_turnover": 500_000_001}, "CENTRAL_LICENCE"),
    ({"activities": ["relabelling"], "manufacturers_in_multiple_states": True}, "REGISTRATION"),
    ({"activities": ["relabelling"]}, "ASK"),
    ({"supplies_other_states": True, "sells_on_own_platform": True}, "CENTRAL_LICENCE"),
    ({"activities": ["hotel"]}, "ESCALATE"),
    ({"premises_location": "railway_station"}, "ESCALATE"),
    ({"has_existing_fssai_licence": True}, "ESCALATE"),
    ({"activities": ["hawker"], "registered_street_vendor": True}, "ESCALATE"),
    ({"activities": ["hawker"], "registered_street_vendor": False}, "REGISTRATION"),
    ({"activities": ["hawker"]}, "ASK"),
    ({"annual_turnover": None}, "ASK"),
    ({"activities": None}, "ASK"),
    ({"special_products": None}, "ASK"),
    ({"special_products": None, "activities": ["retail"]}, "REGISTRATION"),
])
def test_pathway(change, expected):
    assert decide({**BASE, **change}) == expected


@pytest.mark.parametrize("change, expected", [
    ({}, set()),
    ({"supplies_other_states": True}, {"PATH-UNCLEAR-INTERSTATE-SUPPLY"}),
    ({"activities": ["relabelling"], "manufacturers_in_multiple_states": True}, {"PATH-UNCLEAR-RELABELLER-STATES"}),
    ({"activities": ["canteen"], "annual_turnover": 500_000_001}, {"PATH-UNCLEAR-LARGE-CANTEEN"}),
])
def test_unclear_rules_stay_open_next_to_the_pathway(change, expected):
    assert open_rules({**BASE, **change}) == expected


@pytest.mark.parametrize("has_pan, pan_document", [(True, "pan"), (False, "no_pan_declaration")])
def test_registration_documents(has_pan, pan_document):
    facts = {**BASE, "premises_address_matches_id": True, "has_pan": has_pan}
    assert documents(facts) == {
        "applicant_photo", "photo_id", "hygiene_declaration", "permissions_declaration", pan_document,
    }


def test_state_licence_documents_for_a_sole_owner_using_municipal_water():
    facts = {**BASE, "annual_turnover": 20_000_000, "legal_form": "proprietorship",
             "uses_water_as_ingredient": True, "water_source": "municipal"}
    assert documents(facts) == {
        "persons_list", "photo_id", "owner_address_proof", "premises_proof", "proprietorship_declaration",
        "pan", "permissions_declaration", "hygiene_declaration",
        "layout_plan", "unit_photos", "equipment_list", "water_bill", "recall_plan",
    }


def test_relabeller_gives_noc_instead_of_unit_documents():
    facts = {**BASE, "annual_turnover": 20_000_000, "activities": ["relabelling"], "legal_form": "proprietorship",
             "manufacturers_in_multiple_states": False}
    found = documents(facts)
    assert "manufacturer_noc" in found
    assert not found & {"layout_plan", "unit_photos", "equipment_list", "water_test_report"}


@pytest.mark.parametrize("food_at_head_office", [True, False])
def test_factory_documents_follow_the_food_when_there_are_units_in_several_states(food_at_head_office):
    found = documents({**BASE, "premises_in_multiple_states": True, "head_office_has_food_activity": food_at_head_office})
    assert ("layout_plan" in found) == food_at_head_office
    assert "recall_plan" in found


def test_units_in_several_states_need_their_own_licences():
    assert status("DOC-LIC-UNIT-LICENCES", {**BASE, "premises_in_multiple_states": True}) == "APPLICABLE"
    assert status("DOC-LIC-UNIT-LICENCES", BASE) == "INAPPLICABLE"


def test_head_office_without_food_gets_the_conditional_technical_person_rule():
    facts = {**BASE, "premises_in_multiple_states": True, "head_office_has_food_activity": False}
    assert status("COND-LIC-TECHNICAL-PERSON", facts) == "INAPPLICABLE"
    assert status("COND-LIC-TECHNICAL-PERSON-OTHER", facts) == "CONDITIONAL"


def status(rule_id, facts):
    rule = next(r for r in RULES if r["id"] == rule_id)
    result = evaluate(rule["condition"], {**facts, "pathway": decide(facts)})
    return "UNRESOLVED" if result is None else rule["outcome"]["status"] if result else "INAPPLICABLE"


@pytest.mark.parametrize("activities, rule_id, expected", [
    (["general_manufacturing"], "COND-LIC-TECHNICAL-PERSON", "APPLICABLE"),
    (["general_manufacturing"], "COND-LIC-TECHNICAL-PERSON-OTHER", "INAPPLICABLE"),
    (["catering"], "COND-LIC-TECHNICAL-PERSON", "INAPPLICABLE"),
    (["catering"], "COND-LIC-TECHNICAL-PERSON-OTHER", "CONDITIONAL"),
    (["relabelling"], "COND-LIC-RESIDENTIAL-ACCESS-RELABELLER", "CONDITIONAL"),
    (["vegetable_oil"], "COND-LIC-OIL-LABORATORY", "APPLICABLE"),
    (["retail"], "COND-LIC-OIL-LABORATORY", "INAPPLICABLE"),
])
def test_unclear_conditions_are_conditional_not_hard_rules(activities, rule_id, expected):
    facts = {**BASE, "activities": activities, "annual_turnover": 20_000_000, "manufacturers_in_multiple_states": False}
    assert status(rule_id, facts) == expected


@pytest.mark.parametrize("change, rule_id, expected", [
    ({"activities": ["repacking"]}, "DOC-LIC-REPACKER-UNDERTAKING", "CONDITIONAL"),
    ({}, "DOC-LIC-REPACKER-UNDERTAKING", "INAPPLICABLE"),
    ({"special_products": ["packaged_drinking_water"]}, "DOC-LIC-BIS", "CONDITIONAL"),
    ({}, "DOC-LIC-BIS", "INAPPLICABLE"),
    ({"activities": ["export_manufacturing"]}, "DOC-LIC-EOU-CERTIFICATE", "CONDITIONAL"),
    ({"activities": ["merchant_export"]}, "DOC-LIC-EOU-CERTIFICATE", "INAPPLICABLE"),
    ({"activities": ["import"]}, "DOC-LIC-SHARED-WORKSPACE", "CONDITIONAL"),
    ({"activities": ["food_vending"], "registered_street_vendor": False}, "DOC-LIC-SHARED-WORKSPACE", "INAPPLICABLE"),
    ({"sells_on_own_platform": True}, "DOC-LIC-SHARED-WORKSPACE", "INAPPLICABLE"),
    ({"sells_on_own_platform": True, "activities": ["retail"]}, "DOC-LIC-SHARED-WORKSPACE", "CONDITIONAL"),
])
def test_conditional_documents(change, rule_id, expected):
    assert status(rule_id, {**BASE, "annual_turnover": 20_000_000, **change}) == expected


@pytest.mark.parametrize("place", ["railway_station", "airport_or_seaport", "central_government"])
def test_special_premises_are_detected_and_escalated_without_a_pathway(place):
    facts = {**BASE, "premises_location": place}
    assert decide(facts) == "ESCALATE" and status("ESC-SPECIAL-PREMISES", facts) == "APPLICABLE"
