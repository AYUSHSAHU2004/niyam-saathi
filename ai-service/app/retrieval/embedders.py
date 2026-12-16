"""Text embeddings behind one interface, chosen with the EMBEDDER environment variable.

- fastembed: a small multilingual model that runs on the CPU (no API key), so Hindi and Hinglish questions can find
  English passages. The model is downloaded once.
- hashing: words and letter groups hashed into a vector. No download and no model, for tests and CI.
"""

import hashlib
import os
import re
from typing import Protocol

import numpy as np

DIMENSIONS = 384


class Embedder(Protocol):
    name: str
    dimensions: int

    def embed(self, texts: list[str]) -> np.ndarray:
        """One unit-length row for each text."""
        ...


class HashingEmbedder:
    name = "hashing-v1"
    dimensions = DIMENSIONS

    def embed(self, texts: list[str]) -> np.ndarray:
        vectors = np.zeros((len(texts), self.dimensions), dtype=np.float32)
        for row, text in enumerate(texts):
            for feature in self._features(text):
                digest = hashlib.md5(feature.encode()).digest()
                index = int.from_bytes(digest[:4], "little") % self.dimensions
                vectors[row, index] += 1.0 if digest[4] % 2 else -1.0
        norms = np.linalg.norm(vectors, axis=1, keepdims=True)
        return vectors / np.where(norms == 0, 1, norms)

    @staticmethod
    def _features(text: str) -> list[str]:
        words = re.findall(r"\w+", text.lower())
        grams = [word[i:i + 4] for word in words if len(word) > 4 for i in range(len(word) - 3)]
        return words + grams


class FastEmbedEmbedder:
    dimensions = DIMENSIONS

    def __init__(self, model: str):
        from fastembed import TextEmbedding  # only loaded when this embedder is used

        self.name = model
        self._model = TextEmbedding(model_name=model, cache_dir=os.environ.get("MODEL_CACHE"))

    def embed(self, texts: list[str]) -> np.ndarray:
        vectors = np.array(list(self._model.embed(texts, batch_size=32)), dtype=np.float32)
        return vectors / np.linalg.norm(vectors, axis=1, keepdims=True)


def from_environment() -> Embedder:
    choice = os.environ.get("EMBEDDER", "fastembed")
    if choice == "hashing":
        return HashingEmbedder()
    if choice == "fastembed":
        return FastEmbedEmbedder(os.environ.get("EMBEDDING_MODEL", "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"))
    raise ValueError(f"Unknown EMBEDDER {choice!r}: use fastembed or hashing")
