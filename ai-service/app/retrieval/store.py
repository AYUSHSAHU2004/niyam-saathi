"""Passages in PostgreSQL: a pgvector column for meaning and a full-text column for words.

The AI service owns these two tables. Flyway in the orchestrator owns the domain tables, which this service never touches.
"""

import re

import numpy as np
import psycopg
from pgvector.psycopg import register_vector

from .chunks import Chunk, fingerprint
from .embedders import Embedder

SCHEMA = """
CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE IF NOT EXISTS corpus_index (
    only_row    boolean PRIMARY KEY DEFAULT true CHECK (only_row),
    embedder    text NOT NULL,
    fingerprint text NOT NULL,
    built_at    timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS corpus_chunk (
    id        text PRIMARY KEY,
    file      text NOT NULL,
    page      int NOT NULL,
    clause    text,
    text      text NOT NULL,
    embedding vector(384) NOT NULL,
    words     tsvector GENERATED ALWAYS AS (to_tsvector('english', text)) STORED
);
CREATE INDEX IF NOT EXISTS corpus_chunk_words ON corpus_chunk USING gin (words);
"""


class Store:
    def __init__(self, url: str):
        self._url = url

    def _connect(self) -> psycopg.Connection:
        connection = psycopg.connect(self._url, autocommit=False)
        register_vector(connection)
        return connection

    def build(self, chunks: list[Chunk], embedder: Embedder) -> bool:
        """Stores every passage with its embedding. Skips the work if nothing changed. Returns True if it rebuilt."""
        key = fingerprint(chunks)
        with psycopg.connect(self._url, autocommit=True) as connection:
            connection.execute(SCHEMA)
        with self._connect() as connection:
            row = connection.execute("SELECT embedder, fingerprint FROM corpus_index").fetchone()
            if row == (embedder.name, key):
                return False
            vectors = embedder.embed([chunk.text for chunk in chunks])
            connection.execute("DELETE FROM corpus_chunk")
            with connection.cursor() as cursor:
                cursor.executemany(
                    "INSERT INTO corpus_chunk (id, file, page, clause, text, embedding) VALUES (%s, %s, %s, %s, %s, %s)",
                    [(c.id, c.file, c.page, c.clause, c.text, vector) for c, vector in zip(chunks, vectors)])
            connection.execute("""
                INSERT INTO corpus_index (embedder, fingerprint) VALUES (%s, %s)
                ON CONFLICT (only_row) DO UPDATE SET embedder = excluded.embedder, fingerprint = excluded.fingerprint,
                    built_at = now()""", (embedder.name, key))
        return True

    def by_meaning(self, vector: np.ndarray, limit: int) -> list[Chunk]:
        with self._connect() as connection:
            rows = connection.execute(
                "SELECT id, file, page, clause, text FROM corpus_chunk ORDER BY embedding <=> %s LIMIT %s",
                (vector, limit)).fetchall()
        return [Chunk(*row) for row in rows]

    def by_words(self, query: str, limit: int) -> list[Chunk]:
        """Passages that share words with the query, best first. Any one word is enough."""
        words = re.findall(r"[a-z0-9]+", query.lower())
        if not words:
            return []
        with self._connect() as connection:
            rows = connection.execute("""
                WITH query AS (SELECT to_tsquery('english', %s) AS q)
                SELECT id, file, page, clause, text FROM corpus_chunk, query
                WHERE words @@ q ORDER BY ts_rank_cd(words, q) DESC, id LIMIT %s""",
                (" | ".join(words), limit)).fetchall()
        return [Chunk(*row) for row in rows]
