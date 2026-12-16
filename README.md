# Niyam Saathi

A voice-first guide that helps a fictional Indian food business find the right FSSAI pathway: basic registration, state
licence or central licence. It never submits anything, and it never claims approval.

Status: Phase 9 of 21. The API tracks the facts of a business, finds conflicts and unclear answers, picks the next question, runs the rules engine after every change, and escalates what it must not guess. The conversation page is not built yet.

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
| AI service | `ai-service`, Python 3.11 | `pip install -r requirements-dev.txt`, then `python -m pytest` |
| Frontend | `frontend`, Node 24 | `npm ci`, then `npm test` and `npm run build` |

## Read more

- [Scope](docs/scope.md)
- [Architecture](docs/architecture.md)
- [Corpus](corpus/README.md)
- [Rules with unclear sources](rules/REVIEW.md)
- [Test profiles](fixtures/README.md)
