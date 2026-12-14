"""Checks on the service contracts. Run from the project folder: pytest docs"""

import json
import re
from pathlib import Path

import pytest
import yaml
from openapi_spec_validator import validate

ROOT = Path(__file__).parent.parent.parent
ORCHESTRATOR = yaml.safe_load((ROOT / "docs/api/orchestrator.yaml").read_text(encoding="utf-8"))
AI_SERVICE = yaml.safe_load((ROOT / "docs/api/ai-service.yaml").read_text(encoding="utf-8"))
RULES = yaml.safe_load((ROOT / "rules/rules.yaml").read_text(encoding="utf-8"))
MIGRATION = (ROOT / "orchestrator/src/main/resources/db/migration/V1__domain_model.sql").read_text(encoding="utf-8")
BOTH = pytest.mark.parametrize("contract", [ORCHESTRATOR, AI_SERVICE], ids=["orchestrator", "ai-service"])


def schema(name):
    return ORCHESTRATOR["components"]["schemas"][name]


def allowed_in_database(column):
    """The values in the column's CHECK ... IN (...) list."""
    found = re.search(rf"\b{column}\s+text[^,]*?CHECK \({column} IN\s+\((.*?)\)\)", MIGRATION, re.S)
    return set(re.findall(r"'(\w+)'", found.group(1)))


@BOTH
def test_contract_is_valid_openapi(contract):
    validate(contract)


@BOTH
def test_every_endpoint_names_the_phase_that_builds_it(contract):
    for path in contract["paths"].values():
        for method in {"get", "post", "put"} & set(path):
            assert path[method]["x-phase"] >= 5


def test_shared_schemas_are_the_same_in_both_contracts():
    for name in ("Language", "Citation", "Error"):
        assert AI_SERVICE["components"]["schemas"][name] == schema(name)


def test_ai_service_never_returns_a_pathway_or_a_status():
    """Hard rule 2: only the rules engine decides."""
    statuses = schema("RequirementStatus")["enum"]
    for path in AI_SERVICE["paths"].values():
        for method in {"get", "post"} & set(path):
            assert not re.search("pathway|" + "|".join(statuses), json.dumps(path[method]["responses"]), re.I)
    assert not re.search("pathway|" + "|".join(statuses), json.dumps(AI_SERVICE["components"]), re.I)


def test_pathways_match_the_rules():
    assert set(schema("Pathway")["enum"]) == set(RULES["pathwayOrder"])


def test_contract_and_database_allow_the_same_values():
    assert set(schema("SessionState")["enum"]) == allowed_in_database("state")
    assert set(schema("Language")["enum"]) == allowed_in_database("language")
    assert set(schema("Pathway")["enum"]) == allowed_in_database("pathway")
    assert set(schema("EscalationReason")["enum"]) == allowed_in_database("reason")
    assert set(schema("ProfileField")["properties"]["source"]["enum"]) - {None} == allowed_in_database("source")
    statuses = {frozenset(re.findall(r"'(\w+)'", m)) for m in re.findall(r"CHECK \(status IN \((.*?)\)\)", MIGRATION, re.S)}
    assert statuses == {frozenset(schema("FieldStatus")["enum"]), frozenset(schema("RequirementStatus")["enum"])}
    types = re.search(r"CREATE TABLE issue .*?type IN \((.*?)\)", MIGRATION, re.S).group(1)
    assert set(re.findall(r"'(\w+)'", types)) == set(schema("Issue")["properties"]["type"]["enum"])
