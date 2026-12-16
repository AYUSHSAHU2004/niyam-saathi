"""Hybrid search: passages close in meaning and passages that share words, merged by reciprocal rank fusion.

Used ONLY to explain a result and cite the official material. Pathways and statuses come from the rules engine in the
orchestrator, never from here (Hard rule 2).
"""

from .chunks import Chunk
from .embedders import Embedder
from .store import Store

POOL = 20   # passages taken from each method before merging
FUSION = 60  # the usual constant for reciprocal rank fusion


def fuse(*rankings: list[Chunk], limit: int) -> list[Chunk]:
    """A passage ranked high by either method rises. Ties keep the order of the first ranking."""
    scores: dict[str, float] = {}
    chunks: dict[str, Chunk] = {}
    for ranking in rankings:
        for rank, chunk in enumerate(ranking):
            scores[chunk.id] = scores.get(chunk.id, 0) + 1 / (FUSION + rank + 1)
            chunks.setdefault(chunk.id, chunk)
    order = sorted(scores, key=lambda id: -scores[id])
    return [chunks[id] for id in order[:limit]]


class Search:
    def __init__(self, store: Store, embedder: Embedder):
        self.store = store
        self.embedder = embedder

    def by_meaning(self, query: str, limit: int) -> list[Chunk]:
        return self.store.by_meaning(self.embedder.embed([query])[0], limit)

    def by_words(self, query: str, limit: int) -> list[Chunk]:
        return self.store.by_words(query, limit)

    def hybrid(self, query: str, limit: int) -> list[Chunk]:
        return fuse(self.by_meaning(query, POOL), self.by_words(query, POOL), limit=limit)
