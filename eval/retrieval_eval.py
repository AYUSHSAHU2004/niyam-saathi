"""Measures retrieval: does a passage from the expected file and page come back in the top 5?

Run from the project folder, with PostgreSQL running (docker compose up postgres):

    DATABASE_URL=postgresql://niyam:niyam_local_only@localhost:5433/niyam_saathi EMBEDDER=fastembed \
        python eval/retrieval_eval.py

It writes eval/retrieval_report.md. Use the fastembed embedder for the reported numbers.
"""

import json
import os
import sys
import time
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "ai-service"))

from app.retrieval.chunks import corpus_chunks  # noqa: E402
from app.retrieval.embedders import from_environment  # noqa: E402
from app.retrieval.search import Search  # noqa: E402
from app.retrieval.store import Store  # noqa: E402

K = 5
METHODS = ("by_meaning", "by_words", "hybrid")
NAMES = {"by_meaning": "Vector only", "by_words": "Keyword only", "hybrid": "Hybrid (used by /search)"}


def rank_of(passages, expected) -> int | None:
    for rank, passage in enumerate(passages, 1):
        if passage.file == expected["file"] and passage.page == expected["page"]:
            return rank
    return None


def main() -> None:
    questions = json.loads((ROOT / "eval/retrieval_questions.json").read_text(encoding="utf-8"))["questions"]
    store = Store(os.environ["DATABASE_URL"])
    embedder = from_environment()
    chunks = corpus_chunks(ROOT / "corpus")
    started = time.perf_counter()
    store.build(chunks, embedder)
    built = time.perf_counter() - started
    search = Search(store, embedder)

    ranks = {method: {} for method in METHODS}
    for question in questions:
        for method in METHODS:
            ranks[method][question["id"]] = rank_of(getattr(search, method)(question["question"], K), question["expected"])

    def recall(method, ids):
        return sum(1 for id in ids if ranks[method][id] is not None) / len(ids)

    by_language = defaultdict(list)
    for question in questions:
        by_language[question["language"]].append(question["id"])
    all_ids = [question["id"] for question in questions]

    lines = [
        "# Retrieval report",
        "",
        f"Embedder: `{embedder.name}`. Passages: {len(chunks)}. Questions: {len(questions)} "
        f"(from `eval/retrieval_questions.json`). Index built or checked in {built:.1f} s.",
        "",
        f"A question counts as found when a passage from the expected file and page is in the top {K}.",
        "",
        f"| Method | Recall@{K} | English ({len(by_language['en'])}) | Hinglish ({len(by_language['hinglish'])}) | Hindi ({len(by_language['hi'])}) |",
        "|---|---|---|---|---|",
    ]
    for method in METHODS:
        lines.append(f"| {NAMES[method]} | **{recall(method, all_ids):.0%}** | {recall(method, by_language['en']):.0%} | "
                     f"{recall(method, by_language['hinglish']):.0%} | {recall(method, by_language['hi']):.0%} |")
    lines += ["", f"## Questions not found by hybrid search", "",
              "| Question | Language | Expected | Vector rank | Keyword rank |", "|---|---|---|---|---|"]
    misses = [q for q in questions if ranks["hybrid"][q["id"]] is None]
    for question in misses:
        expected = question["expected"]
        lines.append(f"| {question['question']} | {question['language']} | `{expected['file']}`, p. {expected['page']} | "
                     f"{ranks['by_meaning'][question['id']] or '-'} | {ranks['by_words'][question['id']] or '-'} |")
    if not misses:
        lines.append("| None | | | | |")
    lines += ["", "## Limitations", "",
              "- The questions were written by the same team that built the search, from the citations in `rules.yaml`. "
              "They are development questions, not an independent test.",
              "- A question can have more than one good answer in the corpus. Only the cited page counts as found here.",
              "- Keyword search uses English words, so it cannot help with questions written in Devanagari.", ""]
    (ROOT / "eval/retrieval_report.md").write_text("\n".join(lines), encoding="utf-8", newline="\n")
    print("\n".join(lines[6:10 + len(METHODS)]))


if __name__ == "__main__":
    main()
