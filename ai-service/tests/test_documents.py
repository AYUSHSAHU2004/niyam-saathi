"""Document intake on fake documents made by fake_documents.py. Every one says it is not a real document."""

from datetime import date

import pytest
from fastapi.testclient import TestClient

from app import main
from app.documents.fields import labelled_date, read_fields
from app.documents.reader import Text, Unsupported, read
from fake_documents import image, scanned_pdf, text_pdf

BILL = ["ELECTRICITY BILL", "Bill date: 02/11/2026", "Address: 12 Gandhi Road, Kota 324001"]
AGREEMENT = ["RENT AGREEMENT", "Valid till: 31/03/2027", "Premises address: Shop 4, Main Bazaar, Ajmer 305001"]
PAN_CARD = ["PERMANENT ACCOUNT NUMBER CARD", "PAN: AAAAA0000A", "Name: Sample Person"]
STATEMENT = ["STATEMENT OF ACCOUNTS 2025-26", "Total turnover: Rs. 1,70,00,000"]


@pytest.mark.parametrize("make, content_type, method", [
    (text_pdf, "application/pdf", "text layer"), (scanned_pdf, "application/pdf", "ocr"), (image, "image/png", "ocr")])
def test_reads_a_bill_from_a_pdf_a_scan_or_a_photo(make, content_type, method):
    text = read(make(BILL), content_type)
    reading = read_fields(text, "premises_proof")

    assert text.method == method and reading.readable
    assert reading.issued_on == date(2026, 11, 2)
    assert reading.address.replace(" ", "") == "12GandhiRoad,Kota324001"


def test_reads_how_long_a_rent_agreement_is_valid():
    reading = read_fields(read(text_pdf(AGREEMENT), "application/pdf"), "premises_proof")
    assert reading.expires_on == date(2027, 3, 31) and reading.issued_on is None
    assert reading.address == "Shop 4, Main Bazaar, Ajmer 305001"


@pytest.mark.parametrize("make, content_type", [(text_pdf, "application/pdf"), (image, "image/png")])
def test_pan_card_gives_the_fact_and_the_number_is_never_returned(make, content_type):
    reading = read_fields(read(make(PAN_CARD), content_type), "pan")

    assert [(f.field, f.value) for f in reading.facts] == [("has_pan", True)]
    assert "AAAAA0000A" not in str(reading)


@pytest.mark.parametrize("make, content_type", [(text_pdf, "application/pdf"), (image, "image/png")])
def test_statement_gives_the_turnover_in_rupees(make, content_type):
    reading = read_fields(read(make(STATEMENT), content_type), "other")

    assert [(f.field, f.value) for f in reading.facts] == [("annual_turnover", 17_000_000)]
    assert 0 < reading.facts[0].confidence <= 1


def test_blurred_photo_is_unreadable_and_says_nothing():
    reading = read_fields(read(image(BILL, blur=True), "image/png"), "premises_proof")
    assert not reading.readable and reading.facts == [] and reading.address is None


def test_a_value_without_its_label_is_not_guessed():
    reading = read_fields(Text("Some text 02/11/2026 and 12 Gandhi Road with no labels at all", "text layer", None), "photo_id")
    assert reading.issued_on is None and reading.expires_on is None and reading.address is None and reading.facts == []
    assert labelled_date("Bill date: 31/02/2026", "Bill date") is None  # not a real date


@pytest.mark.parametrize("data, content_type", [(b"hello", "text/plain"), (b"not a pdf", "application/pdf"),
                                                (b"not a png", "image/png")])
def test_other_files_are_refused(data, content_type):
    with pytest.raises(Unsupported):
        read(data, content_type)


def test_read_document_endpoint_follows_the_contract():
    client = TestClient(main.app)

    response = client.post("/read-document", data={"documentType": "pan"},
                           files={"file": ("pan.pdf", text_pdf(PAN_CARD), "application/pdf")})
    assert response.status_code == 200
    body = response.json()
    assert body["readable"] is True and body["facts"][0]["field"] == "has_pan"
    assert body["model"] == {"provider": "pdf", "name": "pdfium"}
    assert "AAAAA0000A" not in response.text

    refused = client.post("/read-document", data={"documentType": "pan"}, files={"file": ("a.txt", b"hello", "text/plain")})
    assert refused.status_code == 415
