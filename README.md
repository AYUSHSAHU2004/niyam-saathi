# Niyam Saathi

A voice-first guide that helps a fictional Indian food business find the right FSSAI pathway: basic registration, state
licence or central licence. It never submits anything, and it never claims approval.

Status: Phase 10 of 21. The API tracks the facts of a business, finds conflicts and unclear answers, picks the next question, runs the rules engine after every change, and escalates what it must not guess. The AI service searches the official material for citations finds facts in what the user says and in fake documents, and explains results with a citation on every claim. The conversation page is not built yet.

## Run it

You need Docker.

```
docker compose up --build
```

| Service | Address |
|---|---|
| Frontend | http://localhost:3000 |
| Orchestrator | http://localhost:8080/health |
| AI service | http://localhost:8000/health |
| PostgreSQL | localhost:5433 |

To change a port, copy `.env.example` to `.env`.

## Run the tests

| What | Where | Command |
|---|---|---|
| Corpus, rules, fixtures and contracts | project folder, Python 3.11 | `pip install -r corpus/requirements.txt -r rules/requirements.txt -r docs/api/requirements.txt`, then `pytest corpus rules fixtures docs` |
| Orchestrator | `orchestrator`, Java 21 or newer, Docker running | `./mvnw verify` |
| AI service | `ai-service`, Python 3.11, PostgreSQL running | `pip install -r requirements-dev.txt`, then `TEST_DATABASE_URL=postgresql://niyam:niyam_local_only@localhost:5433/niyam_saathi python -m pytest` |
| Retrieval recall@5 | project folder, PostgreSQL running | `DATABASE_URL=postgresql://niyam:niyam_local_only@localhost:5433/niyam_saathi python eval/retrieval_eval.py` |
| Frontend | `frontend`, Node 24 | `npm ci`, then `npm test` and `npm run build` |

## Read more

- [Scope](docs/scope.md)
- [Architecture](docs/architecture.md)
- [Corpus](corpus/README.md)
- [Rules with unclear sources](rules/REVIEW.md)
- [Test profiles](fixtures/README.md)
