from datetime import date
from decimal import Decimal

from app.services.anomaly import detect_anomalies
from app.services.categorizer import categorize
from app.services.forecast import forecast
from app.services.recurring import detect_recurring
from app.services.statements import parse_csv, parse_pdf


def test_categorizer_uses_known_merchant():
    result = categorize("monthly grocery order", "BigBasket", ["Food", "Other"])
    assert result["category"] == "Food"
    assert 0 <= result["confidence"] <= 1


def test_recurring_is_candidate_only_and_has_next_date():
    items = [
        {"transaction_date": date(2026, 1, 5), "description": "Stream", "merchant": "StreamCo", "amount": Decimal("499"), "direction": "EXPENSE"},
        {"transaction_date": date(2026, 2, 4), "description": "Stream", "merchant": "StreamCo", "amount": Decimal("499"), "direction": "EXPENSE"},
        {"transaction_date": date(2026, 3, 6), "description": "Stream", "merchant": "StreamCo", "amount": Decimal("499"), "direction": "EXPENSE"},
    ]
    result = detect_recurring(items)
    assert result[0]["status"] == "CANDIDATE_REQUIRES_CONFIRMATION"
    assert result[0]["frequency"] == "MONTHLY"
    assert result[0]["estimated_next_date"] == "2026-04-05"


def test_anomaly_handles_insufficient_history():
    assert detect_anomalies([]) == []


def test_forecast_reports_insufficient_data_and_uncertainty():
    assert forecast([10, 12, 11], {})["next_month_expenses"]["confidence"] == "INSUFFICIENT_HISTORY"
    result = forecast([10, 12, 11, 15, 14], {"Food": [2, 3, 4, 5]})
    assert result["is_estimate"] is True
    assert result["next_month_expenses"]["interval_high"] >= result["next_month_expenses"]["value"]


def test_csv_preserves_iso_transaction_dates():
    rows = parse_csv(b"Date,Description,Debit,Credit\n2026-11-03,Coffee,123.45,0\n")
    assert rows[0]["transaction_date"] == date(2026, 11, 3)


def test_pdf_preserves_iso_transaction_dates():
    import fitz

    document = fitz.open()
    page = document.new_page()
    page.insert_text((60, 100), "2026-11-03 Coffee 123.45")
    rows = parse_pdf(document.tobytes())
    document.close()
    assert rows[0]["transaction_date"] == date(2026, 11, 3)
