from collections import defaultdict

import numpy as np
from sklearn.ensemble import IsolationForest


def detect_anomalies(transactions: list[dict]) -> list[dict]:
    expenses = [item for item in transactions if item["direction"] == "EXPENSE"]
    if len(expenses) < 5:
        return []
    amounts = np.asarray([[float(item["amount"])] for item in expenses])
    model = IsolationForest(contamination="auto", random_state=42)
    model.fit(amounts)
    labels = model.predict(amounts)
    categories: dict[str, list[float]] = defaultdict(list)
    for item in expenses:
        categories[item.get("category", "Other")].append(float(item["amount"]))
    output = []
    for item, label in zip(expenses, labels):
        values = categories[item.get("category", "Other")]
        median = float(np.median(values)) if values else 0.0
        amount = float(item["amount"])
        if label == -1 and (median == 0 or amount > median * 1.5):
            output.append({"date": str(item["transaction_date"]), "description": item["description"], "amount": amount,
                           "category": item.get("category", "Other"), "severity": "MEDIUM",
                           "explanation": "This expense differs from the pattern in the supplied history. Please review it."})
    return output
