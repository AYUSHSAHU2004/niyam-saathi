# Architecture

Status: Phase 13. Typed and spoken-as-text input and fake documents work end to end. The AI service searches the official material, finds facts in what the user says and in documents, and explains results with a citation on every claim. The phases in `CLAUDE.md` build the rest.

## Components

```mermaid
flowchart LR
    user([Business owner]) --> frontend

    subgraph stack [docker compose]
        frontend["Frontend<br/>React, Vite, TypeScript"]
        orchestrator["Orchestrator<br/>Spring Boot, Java 21<br/>session, profile, rules engine, outputs"]
        ai["AI service<br/>FastAPI, Python 3.11<br/>speech, extraction, search, explanation, OCR"]
        db[("PostgreSQL 16<br/>pgvector")]
    end

    rules[/"rules/*.yaml"/] --> orchestrator
    corpus[/"corpus/"/] --> ai
    providers["Speech and language providers<br/>chosen in env"]

    frontend -- "/api" --> orchestrator
    orchestrator --> ai
    orchestrator --> db
    ai -- "corpus passages only" --> db
    ai --> providers
```

| Part | Does | Never does |
|---|---|---|
| Frontend | Records, shows and plays. Shows the case panel. | Talk to the AI service directly |
| Orchestrator | Owns the session and the profile. Runs the rules. Writes every output and the audit trail. | Ask a model for a pathway or a status |
| AI service | Turns speech and documents into facts, finds passages, and puts results into simple words. | Decide eligibility, or store anything about a session |
| PostgreSQL | Stores sessions, facts and their history, determinations and the audit trail. | Store unmasked ID numbers |

The contracts are in [api/orchestrator.yaml](api/orchestrator.yaml) and [api/ai-service.yaml](api/ai-service.yaml).
A test checks that no AI service response contains a pathway or a requirement status.

## One turn of the conversation

```mermaid
sequenceDiagram
    actor User
    participant F as Frontend
    participant O as Orchestrator
    participant A as AI service
    User->>F: Speaks or types
    F->>O: Message or audio
    O->>A: Transcribe, then extract facts
    A-->>O: Facts with confidence and the exact words
    O->>O: Update the profile, run the rules, record the change
    O->>A: Explain this determination
    A-->>O: Simple text with citations
    O-->>F: Reply and updated case
    F-->>User: Speaks and shows it
```

Typed facts go straight to the orchestrator, so the rules work even if the AI service is down.

## Session state machine

```mermaid
stateDiagram-v2
    [*] --> INTAKE
    INTAKE --> CLARIFY
    CLARIFY --> CLARIFY: next question
    CLARIFY --> DETERMINE: no pathway fact is open
    CLARIFY --> ESCALATE: still open after two asks
    DETERMINE --> CLARIFY: another fact is needed
    DETERMINE --> CHECKLIST: there is a pathway
    DETERMINE --> ESCALATE: no pathway can be given
    CHECKLIST --> CLARIFY: a fact for the checklist is missing
    CHECKLIST --> DRAFT: nothing to escalate
    CHECKLIST --> ESCALATE: a requirement is unresolved
    DRAFT --> PACK
    ESCALATE --> PACK
    PACK --> [*]
```

`DETERMINE` runs inside each request that changes a fact, so a session never rests in it. Until Phases 16 and 17 build the
outputs, a session stops at `CHECKLIST` or `ESCALATE`.

**Two things can happen in any state:**

- A fact changes. `DETERMINE` runs again and the difference from the previous result is saved.
- The user asks for an approval guarantee, or asks for something outside this journey. The case is escalated.

A gap does not stop a mock application. A missing document or a condition that is not met is listed in it (see [scope.md](scope.md), section 6).

## Facts and questions

```mermaid
stateDiagram-v2
    [*] --> missing
    missing --> provided: a first value
    provided --> verified: the user confirms
    provided --> conflicting: another source disagrees
    verified --> conflicting: another source disagrees
    verified --> provided: the user corrects their own words
    conflicting --> verified: the user confirms one value
```

- The user can also give and confirm a value in one step, which makes it `verified` from any status.
- A critical fact counts for the rules only once it is `verified`. Other facts count once they are `provided`.
- A `conflicting` fact has no value. Every claim is kept, so the user can be asked which one is right.

## Rules engine

The engine is a pure function: confirmed facts and `rules.yaml` in, a determination out. It follows the evaluation steps at
the top of `rules.yaml`, and no model takes part (Hard rule 2). A determination holds:

- the pathway, or none while a fact is missing, the case is out of scope, or the sources leave it unclear
- one status for every rule it evaluated, with its citations, whether an applicable condition is met, and the facts it waits for
- a trace of every rule with the values it looked at

An `UNRESOLVED` rule that waits for no fact is unclear in the official material, and is escalated in Phase 9.

After every change to a fact, the engine runs again in the same request. A new result is saved only when something changed,
with a plain diff from the last saved one, such as "Pathway changed from Registration to State licence because annual_turnover
changed from Rs. 1,20,00,000 to Rs. 1,80,00,000." Nothing is saved while the only change is a critical value waiting to be read
back, because it does not count until then. The question picker reads the open facts from the same result, so the two never disagree.

## Issues

After every change, the open issues are worked out again from the profile and the latest result. Each one has its question,
in the session's language, and keeps its row (and so its count of asks) while it stays open.

| Check | Issue type | Found when |
|---|---|---|
| `missing` | missing | A rule of the current step needs a fact that nobody has given |
| `conflict` | conflict | Sources disagree about a fact that a rule needs, such as what the user said and what a document shows |
| `unclear` | ambiguous | Words could mean more than one value, such as an unclear business category. The field counts as unknown until the user picks one. |
| `near_threshold` | ambiguous | An unconfirmed number is within 10% of a limit in `rules.yaml`. The read-back asks to check it once more. |
| `not_met` | not_met | An applicable condition is not met |

The 10% is our own setting (`checks.near-threshold-margin`), not from the official material. The project owner accepted it on 2026-12-15. Addresses on documents are compared
in `issues/Addresses.java`: a clear answer becomes the documents' value for `premises_address_matches_id`, and an unclear one is
asked about. Phase 13 passes it the addresses.

## Escalation

The triggers of Hard rule 7. Each escalation has its reason, the facts, the citations and one exact question for the authority,
in English like the decision pack. It stays open while its cause lasts.

| Reason | When |
|---|---|
| `OUT_OF_SCOPE` | An escalate rule applies, such as railway premises or an existing licence |
| `RULE_UNRESOLVED` | A rule applies, but the official material does not settle it. The question comes from `rules.yaml`. |
| `STILL_OPEN_AFTER_TWO_ASKS` | A conflict or an unclear answer is still open after two answers |
| `LOW_CONFIDENCE` | An unconfirmed value read with confidence below 0.6 is still not confirmed after two answers |
| `GUARANTEE_REQUESTED` | The user asks for a promise of approval. A fixed list of Hindi, Hinglish and English words finds it, and it stays open for good. |

An ask is counted when the user answers and the issue stays open, so showing a question twice does not count. A value below
0.6 confidence does not count for the rules until it is confirmed. Both 2 and 0.6 are our own settings (`checks.min-confidence`),
not from the official material. An escalated fact is not asked a third time, and the session moves to `ESCALATE` once nothing else
can be asked.

**The next question** is the open fact that most undecided rules depend on. If an issue is open about it, the issue gives the words. Only rules that can still change the result
count, and a tie follows the order of `fields.yaml`. The steps follow `rules.yaml`: first whether the case belongs to this journey, then
the pathway, then the documents and conditions. If the fact already has an unconfirmed value, the question reads it back.

## Data

The schema is in [db/migration](../orchestrator/src/main/resources/db/migration). Flyway applies it when the orchestrator starts.

```mermaid
erDiagram
    session ||--o{ profile_field : "has facts"
    session ||--o{ fact_history : "records changes"
    session ||--o{ document : "has"
    session ||--o{ determination : "is determined by"
    determination ||--|{ requirement : "lists"
    session ||--o{ issue : "has"
    session ||--o{ escalation : "has"
    session ||--o{ decision_pack : "produces"
    determination ||--o{ decision_pack : "is shown in"
    session ||--o{ audit_event : "logs"
```

The database itself enforces three hard rules: a requirement has exactly one status, it has at least one citation, and a
provided or verified fact has a source.

## Retrieval

Used only to explain a result and cite the official material, never to decide anything (Hard rule 2).

- `ai-service/app/retrieval/chunks.py` splits each page of `corpus/text` into passages of up to 900 characters, cut at
  clause headings (such as "Q31", "2.1.3", "List A1" or "Part II"), and keeps the file, page and clause. Superseded
  documents and pages are left out.
- `embedders.py` turns text into 384 numbers. `EMBEDDER=fastembed` runs a small multilingual model on the CPU, with no API
  key. `EMBEDDER=hashing` needs no model, for tests and CI.
- `store.py` keeps the passages in PostgreSQL, with a pgvector column and a full-text column. The AI service owns these two
  tables, and rebuilds them when the corpus or the embedder changes. Flyway owns every other table.
- `search.py` merges the closest passages by meaning and by words with reciprocal rank fusion. `POST /search` returns them.

Recall@5 on 30 development questions is in [eval/retrieval_report.md](../eval/retrieval_report.md).

## Fact extraction

`POST /sessions/{id}/messages` sends what the user said to the AI service, which returns facts only: a value, its confidence and
the exact words that state it. `EXTRACTOR=rules` uses a fixed list of Hindi, Hinglish and English phrases with no model;
`EXTRACTOR=claude` asks Claude (`claude-opus-5-5`) for a strict JSON schema built from `fields.yaml`. Either way, every value is
checked: it must fit its field, and its words must be in what was said, otherwise it is null. Amounts such as "dedh crore" are
turned into rupees from the user's own words. ID numbers in quotes are masked. The orchestrator records each fact as said, so a
critical fact is still read back before the rules use it, and a request for an approval guarantee is declined and escalated.

The 20 code-mixed test utterances are in [eval/extraction_utterances.json](../eval/extraction_utterances.json).

## Explanations

`POST /explain` in the AI service puts a finished determination into simple Hindi or Hinglish. `EXPLAINER=template` writes
fixed sentences from the result; `EXPLAINER=claude` asks Claude for claims tied to numbered sources. Either way, the result goes
through `explanation/guard.py` and is blocked (422, never shown) if any claim:

- says the business is approved, compliant or certified, or promises an outcome, in English, Hinglish or Hindi (Hard rule 4)
- has no citation, or cites a page or quote it was not given (Hard rule 3)
- names a pathway the rules engine did not give, unless a rule for that pathway is still open (Hard rule 2)

## Documents

Fake or test documents only. `POST /sessions/{id}/documents` passes the file to the AI service and never stores it.
`POST /read-document` uses a PDF's text layer when it has one, and OCR (rapidocr, offline) for scans and photos. Small photos
are enlarged first, because OCR misreads small digits. It reads the issue date, expiry date and address only next to their
labels, plus PAN and turnover. ID numbers are masked, including a PAN that OCR misread.

The orchestrator then:

- flags `unreadable`, `expired`, a utility bill `older_than_3_months` and a rent agreement `valid_less_than_6_months`. The two
  limits come from the advisory of 12 April 2024 that `rules.yaml` cites for proof of premises.
- records the document's facts with the source `document`, so a value that differs from the user's is a normal conflict
- compares the photo ID's address with the premises proof's, using the Phase 8 address comparison

## Decisions

| Decision | Reason |
|---|---|
| Plain SQL through Spring's `JdbcClient`, no ORM | The tables are few and the rules engine works on plain objects. |
| Rules stay in YAML, outside the code | They can be reviewed and cited without reading Java. |
| The frontend reaches only the orchestrator, through `/api` | One place for validation, masking and the audit trail. |
| The orchestrator is healthy without the AI service | The typed journey must work on its own. |
| Database tests run on the real PostgreSQL image | pgvector and the checks in the schema do not exist in an in-memory database. |
