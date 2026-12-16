"""Retrieval tests. The database tests need TEST_DATABASE_URL, a PostgreSQL with pgvector (CI starts one).

Run from the ai-service folder: TEST_DATABASE_URL=postgresql://... python -m pytest
"""

import json
import os
import re
from pathlib import Path

import numpy as np
import pytest
from fastapi.testclient import TestClient

from app import main
from app.retrieval.chunks import Chunk, corpus_chunks, heading, page_chunks
from app.retrieval.embedders import HashingEmbedder
from app.retrieval.search import Search, fuse
from app.retrieval.store import Store

ROOT = Path(__file__).parents[2]
CORPUS = ROOT / "corpus"
DATABASE = os.environ.get("TEST_DATABASE_URL")
needs_database = pytest.mark.skipif(not DATABASE and not os.environ.get("CI"), reason="set TEST_DATABASE_URL")


# --- chunks ---

@pytest.mark.parametrize("line, clause", [
    ("Q31. What is the FSSAI License requirement", "Q31"),
    ("2.1.3 Application for license to the Licensing Authority", "2.1.3"),
    ("A1: List of Documents for non-Manufacturing", "List A1"),
    ("Part-II", "Part II"),
    ("Annexure-l", "Annexure 1"),
    ("Annexure-1 and copies of documents mentioned in the Annexure 2", None),
    ("Schedule I as considered necessary.", None),
    ("Turnover up to Rs. 1.5 crore", None),
])
def test_finds_clause_headings(line, clause):
    assert heading(line) == clause


def test_page_is_cut_at_headings_and_each_passage_keeps_its_clause():
    text = "Q1. First question?\nAns: Yes.\nQ2. Second question?\nAns: No."
    chunks = page_chunks("faq.pdf", 3, text)
    assert [(c.id, c.clause, c.text) for c in chunks] == [
        ("faq:p3:0", "Q1", "Q1. First question? Ans: Yes."), ("faq:p3:1", "Q2", "Q2. Second question? Ans: No.")]


def test_long_clause_is_split_with_one_line_of_overlap():
    lines = [f"Line {n} " + "word " * 40 for n in range(10)]
    chunks = page_chunks("long.pdf", 1, "\n".join(lines))
    assert len(chunks) > 1 and all(len(c.text) <= 900 for c in chunks)
    assert chunks[1].text.startswith(chunks[0].text.split("Line ")[-1].join(["Line ", ""])[:10])


def test_corpus_leaves_out_superseded_material():
    manifest = json.loads((CORPUS / "manifest.json").read_text(encoding="utf-8"))["documents"]
    superseded = {d["file"] for d in manifest if d["status"] == "SUPERSEDED"}
    pages = {(d["file"], page) for d in manifest for page in d.get("supersededPages", [])}
    chunks = corpus_chunks(CORPUS)
    assert chunks and not superseded & {c.file for c in chunks}
    assert not pages & {(c.file, c.page) for c in chunks}
    assert len({c.id for c in chunks}) == len(chunks)


# --- embeddings and fusion ---

def test_hashing_embedder_gives_unit_vectors_and_finds_shared_words():
    vectors = HashingEmbedder().embed(["water test report", "water report", "railway station"])
    assert vectors.shape == (3, 384)
    assert np.allclose(np.linalg.norm(vectors, axis=1), 1)
    assert vectors[0] @ vectors[1] > vectors[0] @ vectors[2]


def chunk(id):
    return Chunk(id, "f.pdf", 1, None, id)


def test_fusion_rewards_passages_that_both_methods_find():
    assert [c.id for c in fuse([chunk("a"), chunk("b")], [chunk("b"), chunk("c")], limit=3)] == ["b", "a", "c"]
    assert len(fuse([chunk(str(n)) for n in range(10)], [], limit=5)) == 5


# --- evaluation questions ---

def test_every_retrieval_question_points_at_a_quote_on_its_page():
    questions = json.loads((ROOT / "eval/retrieval_questions.json").read_text(encoding="utf-8"))["questions"]
    assert len(questions) >= 30 and {q["language"] for q in questions} == {"en", "hinglish", "hi"}
    for question in questions:
        expected = question["expected"]
        pages = json.loads((CORPUS / "text" / f"{Path(expected['file']).stem}.json").read_text(encoding="utf-8"))["pages"]
        flat = lambda text: re.sub(r"\s+", "", text).lower().replace("’", "'")  # as rules/test_rules.py does
        assert flat(expected["quote"]) in flat(pages[expected["page"] - 1]["text"]), question["id"]


# --- the store and /search, on a real PostgreSQL ---

@pytest.fixture(scope="module")
def search():
    assert DATABASE, "CI must set TEST_DATABASE_URL"
    store = Store(DATABASE)
    store.build(corpus_chunks(CORPUS), HashingEmbedder())
    return Search(store, HashingEmbedder())


@needs_database
def test_index_is_built_once_and_kept_while_nothing_changes(search):
    assert search.store.build(corpus_chunks(CORPUS), HashingEmbedder()) is False


@needs_database
def test_finds_passages_by_meaning_by_words_and_both(search):
    query = "water test report or municipal water supply bills"
    for method in (search.by_meaning, search.by_words, search.hybrid):
        found = method(query, 5)
        assert len(found) == 5 and all(c.file and c.page >= 1 and c.text for c in found)
    assert any(c.file == "faq-2022-12-21-licensing.pdf" and c.page == 18 for c in search.hybrid(query, 5))
    assert search.by_words("कुछ भी", 5) == []


@needs_database
def test_search_endpoint_returns_passages_as_in_the_contract(search, monkeypatch):
    monkeypatch.setattr(main, "search", search)
    client = TestClient(main.app)

    response = client.post("/search", json={"query": "recall plan", "limit": 3})
    assert response.status_code == 200
    passages = response.json()["passages"]
    assert len(passages) == 3 and set(passages[0]) == {"file", "page", "clause", "text"}
    assert client.post("/search", json={"query": ""}).status_code == 422
    assert client.post("/search", json={"query": "x", "limit": 50}).status_code == 422


def test_search_says_when_the_index_is_not_ready(monkeypatch):
    monkeypatch.setattr(main, "search", None)
    assert TestClient(main.app).post("/search", json={"query": "licence"}).status_code == 503
