"""Fake documents for tests, made on the fly. Every one says it is not real (Hard rule 9: fake or test documents only)."""

import io

from PIL import Image, ImageDraw, ImageFont

MARK = "SAMPLE - NOT A REAL DOCUMENT"


def image(lines: list[str], blur: bool = False) -> bytes:
    """A PNG, like a photo of a document."""
    font = ImageFont.load_default(size=30)
    picture = Image.new("RGB", (1100, 90 + 60 * len(lines)), "white")
    draw = ImageDraw.Draw(picture)
    for row, text in enumerate([MARK, *lines]):
        draw.text((30, 20 + 60 * row), text, fill="black", font=font)
    if blur:
        picture = picture.resize((110, picture.height // 10)).resize(picture.size)
    out = io.BytesIO()
    picture.save(out, "PNG")
    return out.getvalue()


def scanned_pdf(lines: list[str]) -> bytes:
    """A PDF with no text layer, like a scan."""
    out = io.BytesIO()
    Image.open(io.BytesIO(image(lines))).save(out, "PDF", resolution=100)
    return out.getvalue()


def text_pdf(lines: list[str]) -> bytes:
    """A PDF with a text layer, written by hand so no extra library is needed."""
    commands = "BT /F1 14 Tf 50 780 Td 18 TL " + " ".join(f"({escape(text)}) Tj T*" for text in [MARK, *lines]) + " ET"
    objects = [
        "<< /Type /Catalog /Pages 2 0 R >>",
        "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
        f"<< /Length {len(commands)} >>\nstream\n{commands}\nendstream",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    ]
    out = b"%PDF-1.4\n"
    offsets = []
    for number, body in enumerate(objects, 1):
        offsets.append(len(out))
        out += f"{number} 0 obj\n{body}\nendobj\n".encode("latin-1")
    xref = len(out)
    out += f"xref\n0 {len(objects) + 1}\n0000000000 65535 f \n".encode()
    out += b"".join(f"{offset:010d} 00000 n \n".encode() for offset in offsets)
    out += f"trailer\n<< /Size {len(objects) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    return out


def escape(text: str) -> str:
    return text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
