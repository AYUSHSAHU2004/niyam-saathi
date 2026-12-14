# Architecture

Status: scaffold (Phase 5). Only the health endpoints and the database schema exist. The phases in `CLAUDE.md` build the rest.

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

**Two things can happen in any state:**

- A fact changes. `DETERMINE` runs again and the difference from the previous result is saved.
- The user asks for an approval guarantee, or asks for something outside this journey. The case is escalated.

A gap does not stop a mock application. A missing document or a condition that is not met is listed in it (see [scope.md](scope.md), section 6).

## Data

The schema is in [V1__domain_model.sql](../orchestrator/src/main/resources/db/migration/V1__domain_model.sql). Flyway applies it when the orchestrator starts.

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

The table for corpus passages comes in Phase 10, because its vector size depends on the embedding model.

## Decisions

| Decision | Reason |
|---|---|
| Plain SQL through Spring's `JdbcClient`, no ORM | The tables are few and the rules engine works on plain objects. |
| Rules stay in YAML, outside the code | They can be reviewed and cited without reading Java. |
| The frontend reaches only the orchestrator, through `/api` | One place for validation, masking and the audit trail. |
| The orchestrator is healthy without the AI service | The typed journey must work on its own. |
| Database tests run on the real PostgreSQL image | pgvector and the checks in the schema do not exist in an in-memory database. |
