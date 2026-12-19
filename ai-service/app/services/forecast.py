import numpy as np
from sklearn.linear_model import LinearRegression


def _forecast(values: list[float]) -> dict:
    series = np.asarray(values, dtype=float)
    if len(series) < 4:
        return {"value": None, "interval_low": None, "interval_high": None, "confidence": "INSUFFICIENT_HISTORY"}
    x = np.arange(len(series)).reshape(-1, 1)
    model = LinearRegression().fit(x, series)
    predicted = float(model.predict([[len(series)]])[0])
    predicted = max(0.0, predicted)
    residual = series - model.predict(x)
    uncertainty = float(np.std(residual, ddof=1)) if len(series) > 1 else 0.0
    confidence = "MEDIUM" if len(series) >= 9 else "LOW"
    return {"value": round(predicted, 2), "interval_low": round(max(0.0, predicted - 1.96 * uncertainty), 2),
            "interval_high": round(predicted + 1.96 * uncertainty, 2), "confidence": confidence}


def forecast(monthly_expenses: list[float], category_history: dict[str, list[float]]) -> dict:
    total = _forecast(monthly_expenses)
    categories = {name: _forecast(values) for name, values in category_history.items()}
    return {"next_month_expenses": total, "categories": categories,
            "method": "linear_trend_with_residual_interval", "is_estimate": True}
