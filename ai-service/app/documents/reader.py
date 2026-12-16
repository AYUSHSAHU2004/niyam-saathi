"""Text from an uploaded PDF or image. Fake or test documents only: the file is read in memory and never stored.

A PDF's own text layer is used when it has one. A scanned PDF page or a photo goes through OCR (rapidocr, offline).
"""

import io
from dataclasses import dataclass
from functools import cache

import numpy as np
import pypdfium2 as pdfium
from PIL import Image

MAX_PAGES = 5
OCR_DPI = 200
MIN_OCR_WIDTH = 2000  # OCR misreads small text ("1,7o,o0,o0"), so smaller images are enlarged first


@dataclass(frozen=True)
class Text:
    text: str
    method: str               # "text layer" or "ocr"
    confidence: float | None  # the mean OCR score, or None for a text layer


class Unsupported(ValueError):
    pass


@cache
def ocr_engine():
    from rapidocr_onnxruntime import RapidOCR  # loads its models once

    return RapidOCR()


def ocr(image: np.ndarray) -> list[tuple[str, float]]:
    lines, _ = ocr_engine()(image, use_cls=False)
    return [(line[1], float(line[2])) for line in lines or []]


def read(data: bytes, content_type: str) -> Text:
    if content_type == "application/pdf":
        return _pdf(data)
    if content_type in ("image/png", "image/jpeg"):
        try:
            picture = Image.open(io.BytesIO(data)).convert("RGB")
        except OSError as error:
            raise Unsupported("The file is not a readable image") from error
        if picture.width < MIN_OCR_WIDTH:
            factor = -(-MIN_OCR_WIDTH // picture.width)
            picture = picture.resize((picture.width * factor, picture.height * factor), Image.LANCZOS)
        return _ocr_pages([np.array(picture)])
    raise Unsupported(f"{content_type} is not supported: upload a PDF, PNG or JPEG")


def _pdf(data: bytes) -> Text:
    try:
        document = pdfium.PdfDocument(data)
    except pdfium.PdfiumError as error:
        raise Unsupported("The file is not a readable PDF") from error
    pages = [document[i] for i in range(min(len(document), MAX_PAGES))]
    layer = "\n".join(page.get_textpage().get_text_range() for page in pages).strip()
    if len(layer) >= 20:
        return Text(layer, "text layer", None)
    return _ocr_pages([page.render(scale=OCR_DPI / 72).to_numpy() for page in pages])


def _ocr_pages(images: list[np.ndarray]) -> Text:
    lines = [line for image in images for line in ocr(image)]
    scores = [score for _, score in lines]
    return Text("\n".join(text for text, _ in lines), "ocr", sum(scores) / len(scores) if scores else 0.0)
