"""Run from the ai-service folder: python -m pytest"""

from pathlib import Path

import yaml
from fastapi.testclient import TestClient

from app.main import app

CONTRACT = Path(__file__).parents[2] / "docs/api/ai-service.yaml"


def test_health():
    response = TestClient(app).get("/health")

    assert response.status_code == 200
    assert response.json() == {"status": "ok"}


def test_every_endpoint_is_in_the_contract():
    contract = yaml.safe_load(CONTRACT.read_text(encoding="utf-8"))

    for path, methods in app.openapi()["paths"].items():
        assert set(methods) <= set(contract["paths"][path])
