# Project: Voice-first Government Interface Navigator — EY Techathon 7.0, Problem Statement 3

## What we're building
A voice-first assistant that guides a FICTIONAL Indian MSME through ONE regulatory journey:
**FSSAI food business registration / licence** (basic registration vs state licence vs central licence).
It must work out the correct pathway from official FSSAI material, ask for missing facts, explain the requirements in simple Hindi/Hinglish,
build a document checklist, draft a MOCK submission or an escalation, and produce an auditable
"regulatory-readiness decision pack".

## Hard rules (never break these)
1. ONE journey only (FSSAI). Do not build a general MSME chatbot.
2. Eligibility and pathway decisions come ONLY from the deterministic rules engine (`rules.yaml`).
   The LLM may extract facts and explain results. It must NEVER decide eligibility.
3. Every requirement and threshold must cite official material (doc + page + clause) from `/corpus`.
   NEVER write thresholds, fees or document lists from memory. If something isn't in the corpus, stop and ask me.
4. Never claim approval, compliance or certification. Never make real submissions. Every mock output is
   watermarked "MOCK — NOT SUBMITTED". Block phrases like "approved", "you are compliant", "guaranteed".
5. Every requirement has exactly one status: APPLICABLE | CONDITIONAL | INAPPLICABLE | UNRESOLVED.
6. Ask for missing facts BEFORE determining the pathway. Read critical facts back to the user for confirmation.
7. Escalate (don't guess) when: a rule is unresolved, a conflict is still open after 2 asks, extraction confidence is low,
   the activity is out of scope, or the user asks for an approval guarantee.
8. Business profiles are built dynamically at runtime (organizer upload + speech + documents).
   Nothing about a specific business is hardcoded in app code.
9. Use only fake or test documents. Mask ID numbers in storage and logs.

## Tech stack
- Frontend: React + Vite + TypeScript
- Orchestrator + rules engine: Spring Boot 3, Java 21
- DB: PostgreSQL 16 + pgvector
- AI service: Python 3.11 FastAPI (speech-to-text, text-to-speech, LLM, retrieval, OCR), each provider behind an interface and swappable via env
- Infra: docker-compose locally, GitHub Actions CI
- Monorepo layout: /frontend /orchestrator /ai-service /corpus /rules /fixtures /eval /docs

## Core domain model
- Session(id, state, language, createdAt)
- BusinessProfile: each field = {value, source: organizer|speech|document|user_confirmed, confidence, status: missing|provided|conflicting|verified, evidenceQuote}
- FactHistory (every change, with old/new value and the reason)
- Document(type, extractedFields, issues[])
- Determination(pathway, ruleTrace[], diffFromPrevious)
- Requirement(ruleId, status, explanation, citations[])
- Issue(type: missing|conflict|ambiguous|not_met, fields[], questionToAsk)
- Escalation(reason, facts, citations, questionForAuthority)
- DecisionPack, AuditEvent

Session state machine: INTAKE → CLARIFY → DETERMINE → CHECKLIST → DRAFT | ESCALATE → PACK
(a fact change in any state re-runs DETERMINE and records the diff)

## Working agreement
- Do ONE phase at a time. Before coding, give me a short plan (files to create/change). After coding:
  run the tests, show the results, list what's done vs. not done, and stop.
- Don't start the next phase until I say so.
- Don't run git commit/push. At the end of each phase, give me a one-line commit message (no Co-Authored-By, no AI attribution).
- Keep code simple and readable. No over-engineering. Prefer pure functions in the rules engine.
- If something is ambiguous or needs official material you don't have, ASK. Don't assume.

## Phases

### Stage A — Scope and grounding
**Phase 1 — Scope.** Write `/docs/scope.md`: journey, persona (Hinglish-speaking food business owner), languages (Hindi + Hinglish),
out of scope, and a mapping of the 5 mandatory demo cases to concrete scenarios:
(a) a business fact change that flips the pathway, (b) a missing document, (c) an ambiguous eligibility case, (d) a requirement not met,
(e) a case needing clarification from the authority.
Done: scope.md reviewed by me.

**Phase 2 — Corpus.** I will put official PDFs in `/corpus`. You build `/corpus/manifest.json`
(file, title, source URL, download date, version) and a script that extracts text per page with page numbers.
Done: every file listed, text extracted with page numbers.

**Phase 3 — Rules spec.** Build `/rules/rules.yaml` from the corpus. Each rule: id, description, condition
(over profile fields), outcome status, requiredDocuments[], citation{file, page, clause}.
Also list every profile field the rules need in `/rules/fields.yaml` (name, type, question to ask in Hindi and English, why it matters).
Mark anything uncertain `NEEDS_REVIEW`. Done: every rule has a citation, and I've reviewed the NEEDS_REVIEW items.

**Phase 4 — Golden fixtures.** Create ~20 fictional profiles in `/fixtures/golden/*.json` covering normal cases, threshold edges,
mixed activities, inter-state supply, missing docs, and conflicts. For each, draft the expected pathway, requirement
statuses, checklist and escalations, marked `"labelStatus": "DRAFT"`. I will verify them and change it to `VERIFIED`.
Put 5 more in `/fixtures/unseen/` and never use them during development.
Done: fixtures committed; tests only use VERIFIED ones.

**Phase 5 — Architecture and scaffold.** Monorepo, docker-compose (postgres+pgvector, orchestrator, ai-service, frontend),
health endpoints, Flyway migrations for the domain model, OpenAPI contracts between services, and a CI workflow that runs all tests.
Add `/docs/architecture.md` with a component diagram and the state machine (mermaid).
Done: `docker compose up` works, CI is green.

### Stage B — Deterministic core (typed input only, no AI)
**Phase 6 — Profile tracking and next-question picker.** Profile service with field status tracking. The next-question picker
chooses the missing field that would most change the pathway (based on which rules depend on it).
Organizer profile upload (JSON) pre-fills fields with source=organizer.
Done: unit tests for status transitions and question order.

**Phase 7 — Rules engine.** Pure Java evaluator: profile + rules.yaml gives a Determination (pathway, requirement statuses, rule trace).
Re-evaluation produces a human-readable diff ("pathway changed from X to Y because field Z changed").
Done: 100% of the VERIFIED golden fixtures pass.

**Phase 8 — Conflicts and ambiguity.** Cross-field checks (spoken vs. document values, address mismatches, values near a threshold,
unclear business category) produce Issue objects with the question to ask.
Done: tests for each issue type.

**Phase 9 — Escalation.** Implement the escalation triggers from Hard rule 7. Generate an Escalation with the reason, facts, citations
and the exact question for the authority. Done: tests for every trigger.

### Stage C — AI layer
**Phase 10 — Retrieval.** Chunk the corpus with file/page/clause metadata, embed into pgvector, hybrid search (vector + keyword).
Used ONLY for explanations and citations. Create `/eval/retrieval_questions.json` (~30 questions with the expected chunk).
Done: report recall@5.

**Phase 11 — Fact extraction.** Endpoint: transcript (Hindi/Hinglish/English) → JSON-schema facts, each with
{value, confidence, evidenceQuote}. If a fact wasn't stated, return null (never guess). Normalize units (lakh/crore → number).
Done: tests on ~20 code-mixed utterances.

**Phase 12 — Explanations.** Input: the Determination plus retrieved chunks. Output: a simple explanation in the user's language,
with a citation on every claim. Add a post-check that blocks forbidden phrases (Hard rule 4) and any claim without a citation.
Done: tests showing forbidden output gets blocked.

**Phase 13 — Document intake.** Upload image/PDF → OCR → field extraction → compare with the profile → flag
mismatched/expired/unreadable. Mask ID numbers. Fake documents only. Done: tests with sample fake documents.

### Stage D — Voice
**Phase 14 — Speech-to-text benchmark.** Speech-to-text interface with 2–3 providers (e.g. Sarvam, Bhashini, AI4Bharat or Whisper, configurable).
A script runs my recorded clips in `/eval/audio/` (with reference transcripts) and reports WER, latency and cost per minute.
Add a domain glossary (FSSAI, licence, turnover, lakh, crore…). Done: comparison table in `/eval/stt_report.md`.

**Phase 15 — Voice loop.** Push-to-talk, the chosen speech-to-text provider, short text-to-speech replies, text fallback,
read-back confirmation of critical facts ("Aapne bataya turnover X hai — sahi hai?"),
and accessibility options (large text, slower speech). Log per-stage latency.
Done: a full voice conversation works end to end locally.

### Stage E — Outputs
**Phase 16 — Checklist and mock submission.** Checklist per business (have / missing / conditional). Mock application
pre-filled from VERIFIED facts only, watermarked. If blocked, generate an escalation letter instead.
Done: generated for every golden fixture.

**Phase 17 — Decision pack.** HTML + PDF with: the profile with each fact's source, the pathway and why (rule trace),
requirements with statuses and citations, the checklist, open issues, escalations, an audit trail (fact changes,
model/provider versions, timestamps) and a disclaimer. Done: pack generated for every golden fixture.

**Phase 18 — Frontend.** Conversation pane (voice + text) plus a live case panel showing facts with their source/status,
requirement statuses, and the current pathway, highlighting changes when a fact changes. Download buttons for the pack, mock form
and escalation. Done: all 5 demo cases can be run through the UI.

### Stage F — Evaluation, cost and demo
**Phase 19 — Evaluation harness.** `/eval/run_eval` compares (1) a baseline: plain LLM with no rules or retrieval, and
(2) our system, on the golden fixtures and then the unseen ones. Metrics: pathway accuracy, requirement-status accuracy,
checklist precision/recall, escalation precision/recall, unsafe-claim rate, WER. Write `/eval/report.md`
including failed cases and limitations, stated honestly. Done: report generated.

**Phase 20 — Latency and unit economics.** Per-stage latency p50/p95 (speech-to-text, LLM, text-to-speech, end to end) and cost per session
(speech minutes, tokens, speech characters, infra), projected for 1k and 100k sessions. Write `/docs/unit_economics.md`.
Done: numbers come from real runs, not estimates.

**Phase 21 — Deploy and demo.** Deploy the stack, seed the demo scenarios, write `/docs/demo_script.md` covering the 5 mandatory cases
in order, and finish the README (setup, architecture, limitations). Done: a full demo runs on the deployed URL.

## Start
Read this file fully, confirm you understand the hard rules, then wait for me to say "Do Phase 1".
