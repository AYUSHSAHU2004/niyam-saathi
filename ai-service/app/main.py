"""AI service. The contract is docs/api/ai-service.yaml."""

from fastapi import FastAPI

app = FastAPI(title="Niyam Saathi AI service", version="0.1.0")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}
