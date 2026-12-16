"""AI service. The contract is docs/api/ai-service.yaml."""

import logging
import os
import threading
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from .documents.fields import read_fields
from .documents.reader import Unsupported, read
from .explanation.explainers import TemplateExplainer
from .explanation.guard import Blocked
from .extraction.facts import fields
from .extraction.rules_extractor import RulesExtractor
from .retrieval.chunks import corpus_chunks
from .retrieval.embedders import from_environment
from .retrieval.search import Search
from .retrieval.store import Store

log = logging.getLogger(__name__)
search: Search | None = None
extractor = None
explainer = None


def choose_extractor():
    """EXTRACTOR=rules (offline phrase list, the default) or claude (needs Anthropic credentials)."""
    choice = os.environ.get("EXTRACTOR", "rules")
    if choice == "claude":
        from .extraction.claude_extractor import ClaudeExtractor
        return ClaudeExtractor()
    if choice == "rules":
        return RulesExtractor()
    raise ValueError(f"Unknown EXTRACTOR {choice!r}: use rules or claude")


def choose_explainer():
    """EXPLAINER=template (fixed sentences, the default) or claude (needs Anthropic credentials)."""
    choice = os.environ.get("EXPLAINER", "template")
    if choice == "claude":
        from .explanation.explainers import ClaudeExplainer
        return ClaudeExplainer()
    if choice == "template":
        return TemplateExplainer()
    raise ValueError(f"Unknown EXPLAINER {choice!r}: use template or claude")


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
    global extractor, explainer
    extractor = choose_extractor()
    explainer = choose_explainer()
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


class ExtractRequest(BaseModel):
    text: str = Field(min_length=1, description="Hindi, Hinglish or English")
    fields: list[str] = Field(min_length=1)


class ExtractedFact(BaseModel):
    field: str
    value: bool | int | str | list[str] | None
    confidence: float | None
    evidenceQuote: str | None


class ModelInfo(BaseModel):
    provider: str
    name: str


class ExtractResponse(BaseModel):
    facts: list[ExtractedFact]
    model: ModelInfo


@app.post("/extract-facts")
def extract_facts(request: ExtractRequest) -> ExtractResponse:
    """Facts stated in the text. A fact that was not stated is null: never guessed."""
    unknown = [name for name in request.fields if name not in fields()]
    if unknown:
        raise HTTPException(status_code=422, detail=f"Not in fields.yaml: {', '.join(unknown)}")
    chosen = extractor or choose_extractor()
    found = chosen.extract(request.text, request.fields)
    return ExtractResponse(
        facts=[ExtractedFact(field=f.field, value=f.value, confidence=f.confidence, evidenceQuote=f.evidence_quote) for f in found],
        model=ModelInfo(provider="anthropic" if chosen.name.startswith("claude") else "rules", name=chosen.name))


class CitationModel(BaseModel):
    file: str
    page: int = Field(ge=1)
    clause: str | None = None
    quote: str


class RequirementModel(BaseModel):
    ruleId: str
    status: str
    explanation: str
    citations: list[CitationModel]
    met: str | None = None
    waitingFor: list[str] = []


class DeterminationModel(BaseModel):
    pathway: str | None
    requirements: list[RequirementModel]


class ExplainRequest(BaseModel):
    language: str = Field(pattern="^(hi|hinglish)$")
    determination: DeterminationModel
    passages: list[Passage] = []


class ClaimModel(BaseModel):
    text: str
    citations: list[CitationModel]


class ExplainResponse(BaseModel):
    claims: list[ClaimModel]
    model: ModelInfo


@app.post("/explain", response_model=ExplainResponse)
def explain(request: ExplainRequest):
    """The determination in simple words. Blocked output is never returned: 422 says why it was blocked."""
    chosen = explainer or choose_explainer()
    try:
        claims = chosen.explain(request.language, request.determination.model_dump(),
                                [p.model_dump() for p in request.passages])
    except Blocked as blocked:
        return JSONResponse(status_code=422, content={"message": "The explanation was blocked by the safety check",
                                                      "reasons": blocked.reasons})
    return ExplainResponse(
        claims=[ClaimModel(text=c.text, citations=[CitationModel(file=x.file, page=x.page, clause=x.clause, quote=x.quote)
                                                   for x in c.citations]) for c in claims],
        model=ModelInfo(provider="anthropic" if chosen.name.startswith("claude") else "template", name=chosen.name))


MAX_DOCUMENT_BYTES = 10 * 1024 * 1024


class DocumentReading(BaseModel):
    readable: bool
    issuedOn: str | None
    expiresOn: str | None
    address: str | None
    facts: list[ExtractedFact]
    model: ModelInfo


@app.post("/read-document")
async def read_document(file: UploadFile = File(...), documentType: str = Form(...)) -> DocumentReading:
    """What a fake or test document says. The file is read in memory and never stored. ID numbers are masked."""
    data = await file.read()
    if len(data) > MAX_DOCUMENT_BYTES:
        raise HTTPException(status_code=413, detail="The file is larger than 10 MB")
    try:
        text = read(data, file.content_type or "")
    except Unsupported as error:
        raise HTTPException(status_code=415, detail=str(error))
    reading = read_fields(text, documentType)
    return DocumentReading(
        readable=reading.readable,
        issuedOn=reading.issued_on.isoformat() if reading.issued_on else None,
        expiresOn=reading.expires_on.isoformat() if reading.expires_on else None,
        address=reading.address,
        facts=[ExtractedFact(field=f.field, value=f.value, confidence=f.confidence, evidenceQuote=f.evidence_quote)
               for f in reading.facts],
        model=ModelInfo(provider="ocr" if text.method == "ocr" else "pdf", name="rapidocr" if text.method == "ocr" else "pdfium"))

