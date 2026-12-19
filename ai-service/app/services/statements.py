import csv
import io
import re
from datetime import date
from decimal import Decimal, InvalidOperation

import fitz
import pandas as pd
import pdfplumber
from fastapi import HTTPException, UploadFile, status

from app.services.categorizer import categorize

MAX_BYTES = 10 * 1024 * 1024
DATE_RE = re.compile(r"(?P<date>\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}-\d{2}-\d{2})")
AMOUNT_RE = re.compile(r"(?<!\w)(?:INR|Rs\.?|₹)?\s*([-+]?\d[\d,]*\.\d{2})(?!\w)", re.IGNORECASE)
ALIASES = {
    "date": ["date", "transaction date", "txn date", "value date", "posting date"],
    "description": ["description", "narration", "particulars", "details", "merchant", "transaction details"],
    "debit": ["debit", "withdrawal", "withdrawals", "amount debited", "dr"],
    "credit": ["credit", "deposit", "deposits", "amount credited", "cr"],
    "amount": ["amount", "transaction amount"],
    "direction": ["type", "direction", "transaction type"],
    "reference": ["reference", "reference number", "transaction id", "utr", "ref no"],
}


def _find_column(columns, kind):
    normalized = {str(column).strip().lower(): column for column in columns}
    for alias in ALIASES[kind]:
        if alias in normalized:
            return normalized[alias]
    return None


def _amount(raw) -> Decimal:
    value = str(raw).replace(",", "").replace("₹", "").replace("INR", "").strip()
    if value in {"", "nan", "None"}:
        return Decimal("0")
    try:
        return abs(Decimal(value))
    except InvalidOperation as exc:
        raise ValueError("Invalid amount in statement") from exc


def _date(raw) -> date:
    value = str(raw).strip()
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", value):
        return date.fromisoformat(value)
    parsed = pd.to_datetime(value, errors="raise", dayfirst=True)
    return parsed.date()


def _transaction(row: dict, date_col, desc_col, debit_col, credit_col, amount_col, direction_col, ref_col):
    transaction_date = _date(row[date_col])
    description = str(row[desc_col]).strip()[:500]
    if not description or description.lower() == "nan":
        raise ValueError("Missing transaction description")
    debit = _amount(row[debit_col]) if debit_col else Decimal("0")
    credit = _amount(row[credit_col]) if credit_col else Decimal("0")
    if debit_col or credit_col:
        if debit > 0 and credit > 0:
            raise ValueError("A row has both a debit and credit amount")
        amount = debit or credit
        direction = "EXPENSE" if debit > 0 else "INCOME"
    else:
        raw_amount = Decimal(str(row[amount_col]).replace(",", "").strip())
        if direction_col:
            raw_direction = str(row[direction_col]).strip().lower()
            direction = "INCOME" if any(word in raw_direction for word in ("credit", "income", "deposit", "cr")) else "EXPENSE"
        else:
            direction = "INCOME" if raw_amount < 0 else "EXPENSE"
        amount = abs(raw_amount)
    if amount <= 0:
        raise ValueError("Amount must be greater than zero")
    reference = str(row[ref_col]).strip()[:160] if ref_col and row.get(ref_col) is not None else None
    return {"transaction_date": transaction_date, "description": description, "merchant": description[:200],
            "amount": amount, "direction": direction, "reference": reference,
            "suggested_category": categorize(description)["category"], "duplicate_status": "REVIEW"}


def parse_csv(content: bytes) -> list[dict]:
    try:
        frame = pd.read_csv(io.BytesIO(content), dtype=str, keep_default_na=False)
    except Exception as exc:
        raise HTTPException(status_code=422, detail="CSV could not be read.") from exc
    if frame.empty:
        raise HTTPException(status_code=422, detail="CSV contains no transaction rows.")
    columns = {kind: _find_column(frame.columns, kind) for kind in ALIASES}
    if not columns["date"] or not columns["description"] or not (columns["amount"] or columns["debit"] or columns["credit"]):
        raise HTTPException(status_code=422, detail="CSV needs date, description, and debit/credit or amount columns. Rename columns to standard bank statement labels and retry.")
    output = []
    for index, row in frame.iterrows():
        try:
            output.append(_transaction(row.to_dict(), columns["date"], columns["description"], columns["debit"], columns["credit"], columns["amount"], columns["direction"], columns["reference"]))
        except Exception as exc:
            raise HTTPException(status_code=422, detail=f"CSV row {index + 2} could not be parsed: {exc}") from exc
    return output


def parse_pdf(content: bytes, password: str | None = None) -> list[dict]:
    lines = []
    try:
        with pdfplumber.open(io.BytesIO(content), password=password or "") as pdf:
            for page in pdf.pages:
                text = page.extract_text(layout=False) or ""
                lines.extend(text.splitlines())
        if not any(line.strip() for line in lines):
            document = fitz.open(stream=content, filetype="pdf")
            if document.needs_pass and not document.authenticate(password or ""):
                raise HTTPException(status_code=422, detail="Password-protected PDF could not be opened with the supplied password.")
            for page in document:
                text = page.get_text("text")
                if not text.strip():
                    try:
                        text = page.get_textpage_ocr().extractText()
                    except Exception:
                        text = ""
                lines.extend(text.splitlines())
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=422, detail="PDF could not be read. Check that it is a valid statement and that its password is correct.") from exc
    transactions = []
    for line in lines:
        date_match = DATE_RE.search(line)
        amounts = AMOUNT_RE.findall(line)
        if not date_match or not amounts:
            continue
        try:
            transaction_date = _date(date_match.group("date"))
            amount = _amount(amounts[-1])
            description = line[:date_match.start()] + line[date_match.end():]
            description = re.sub(AMOUNT_RE, "", description).strip(" |\t-")
            if not description or amount == 0:
                continue
            lower = line.lower()
            direction = "INCOME" if any(mark in lower for mark in ("credit", "deposit", "salary", "cr.")) else "EXPENSE"
            transactions.append({"transaction_date": transaction_date, "description": description[:500], "merchant": description[:200], "amount": amount,
                "direction": direction, "reference": None, "suggested_category": categorize(description)["category"], "duplicate_status": "REVIEW"})
        except Exception:
            continue
    if not transactions:
        raise HTTPException(status_code=422, detail="No transactions could be extracted from this PDF. Scanned statements require readable OCR text or a CSV export.")
    return transactions


async def parse_upload(file: UploadFile, password: str | None = None) -> list[dict]:
    name = (file.filename or "").lower()
    if not name.endswith((".pdf", ".csv")):
        raise HTTPException(status_code=415, detail="Only PDF and CSV statements are supported.")
    if file.content_type not in {"application/pdf", "text/csv", "application/vnd.ms-excel", "application/octet-stream", None}:
        raise HTTPException(status_code=415, detail="File content type does not match a supported statement format.")
    content = await file.read(MAX_BYTES + 1)
    if len(content) > MAX_BYTES:
        raise HTTPException(status_code=413, detail="Statement exceeds the 10 MB file limit.")
    if not content:
        raise HTTPException(status_code=400, detail="The uploaded statement is empty.")
    return parse_pdf(content, password) if name.endswith(".pdf") else parse_csv(content)
