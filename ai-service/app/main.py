"""AI service. The contract is docs/api/ai-service.yaml."""

import logging
import os
import threading
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from .retrieval.chunks import corpus_chunks
from .retrieval.embedders import from_environment
from .retrieval.search import Search
from .retrieval.store import Store

log = logging.getLogger(__name__)
search: Search | None = None


def build_index() -> None:
    """Loads the corpus into the store. Runs in the background, so the service answers /health at once."""
    global search
    store = Store(os.environ["DATABASE_URL"])
    embedder = from_environment()
    chunks = corpus_chunks(Path(os.environ.get("CORPUS_DIR", "../corpus")))
    rebuilt = store.build(chunks, embedder)
    log.warning("Corpus index ready: %d passages, embedder %s, %s", len(chunks), embedder.name,
                "rebuilt" if rebuilt else "unchanged")
    search = Search(store, embedder)


@asynccontextmanager
async def lifespan(_: FastAPI):
    if os.environ.get("DATABASE_URL"):
        threading.Thread(target=build_index, daemon=True).start()
    yield


app = FastAPI(title="Niyam Saathi AI service", version="0.1.0", lifespan=lifespan)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


class SearchRequest(BaseModel):
    query: str = Field(min_length=1)
    limit: int = Field(default=5, ge=1, le=20)


class Passage(BaseModel):
    file: str
    page: int
    clause: str | None
    text: str


class SearchResponse(BaseModel):
    passages: list[Passage]


@app.post("/search")
def search_corpus(request: SearchRequest) -> SearchResponse:
    """Passages of the official material, best match first. Only for explanations and citations."""
    if search is None:
        raise HTTPException(status_code=503, detail="The corpus index is not ready yet")
    found = search.hybrid(request.query, request.limit)
    return SearchResponse(passages=[Passage(file=c.file, page=c.page, clause=c.clause, text=c.text) for c in found])
