from collections import defaultdict
from datetime import date


def detect_recurring(transactions: list[dict]) -> list[dict]:
    groups: dict[str, list[dict]] = defaultdict(list)
    for item in transactions:
        if item["direction"] != "EXPENSE":
            continue
        key = (item.get("merchant") or item["description"]).strip().lower()
        key = " ".join(key.split())
        groups[key].append(item)
    candidates = []
    for merchant, items in groups.items():
        if len(items) < 2:
            continue
        items = sorted(items, key=lambda item: item["transaction_date"])
        amounts = [float(item["amount"]) for item in items]
        midpoint = sorted(amounts)[len(amounts) // 2]
        if midpoint == 0 or max(abs(value - midpoint) / midpoint for value in amounts) > 0.15:
            continue
        gaps = [(items[i]["transaction_date"] - items[i - 1]["transaction_date"]).days for i in range(1, len(items))]
        average_gap = sum(gaps) / len(gaps)
        if 6 <= average_gap <= 10:
            frequency, days = "WEEKLY", 7
        elif 25 <= average_gap <= 35:
            frequency, days = "MONTHLY", 30
        elif 80 <= average_gap <= 100:
            frequency, days = "QUARTERLY", 90
        elif 350 <= average_gap <= 380:
            frequency, days = "YEARLY", 365
        else:
            continue
        candidates.append({"merchant": merchant, "average_amount": round(sum(amounts) / len(amounts), 2),
                           "frequency": frequency, "observations": len(items),
                           "estimated_next_date": str(items[-1]["transaction_date"].fromordinal(items[-1]["transaction_date"].toordinal() + days)),
                           "status": "CANDIDATE_REQUIRES_CONFIRMATION"})
    return candidates
