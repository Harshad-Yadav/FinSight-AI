import re

import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.pipeline import Pipeline

TRAINING = {
    "Food": ["restaurant cafe coffee pizza grocery supermarket food delivery bakery swiggy zomato bigbasket blinkit uber eats"],
    "Shopping": ["amazon flipkart clothing shoes electronics shopping mall purchase order myntra ajio"],
    "Transportation": ["uber ola metro train bus flight petrol fuel parking taxi irctc rapido"],
    "Entertainment": ["movie cinema theatre concert music streaming games book subscription netflix spotify"],
    "Healthcare": ["pharmacy doctor hospital clinic medical medicine health lab apollo pharmacy"],
    "Education": ["school course tuition university exam books education udemy coursera"],
    "Utilities": ["electricity water gas internet mobile phone broadband bill recharge airtel jio"],
    "Rent": ["rent lease landlord housing apartment home maintenance"],
    "Travel": ["hotel booking travel trip resort vacation airbnb makemytrip yatra"],
    "Other": ["transfer payment charge atm cash withdrawal miscellaneous other"],
}


def _tokens(text: str) -> str:
    return re.sub(r"[^a-z0-9 ]+", " ", text.lower()).strip()


_train_text: list[str] = []
_labels: list[str] = []
for _category, _examples in TRAINING.items():
    for _word in _examples[0].split():
        _train_text.append(f"{_category} {_word} {_word}")
        _labels.append(_category)

_model = Pipeline(
    [
        ("tfidf", TfidfVectorizer(ngram_range=(1, 2), sublinear_tf=True)),
        ("classifier", LogisticRegression(max_iter=500, class_weight="balanced")),
    ]
)
_model.fit([_tokens(item) for item in _train_text], _labels)


def categorize(description: str, merchant: str | None = None, allowed: list[str] | None = None) -> dict:
    text = _tokens(f"{merchant or ''} {description}")
    probabilities = _model.predict_proba([text])[0]
    classes = _model.classes_
    ranking = sorted(zip(classes, probabilities), key=lambda pair: pair[1], reverse=True)
    category, confidence = ranking[0]
    allowed_names = {name.lower(): name for name in allowed or []}
    if allowed_names and category.lower() not in allowed_names:
        category = "Other" if "other" in allowed_names else (allowed or ["Other"])[-1]
    return {"category": category, "confidence": float(np.clip(confidence, 0.0, 1.0)), "method": "tfidf_logistic_regression"}
