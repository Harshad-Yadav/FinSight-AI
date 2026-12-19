from datetime import date
from decimal import Decimal
from typing import Literal

from pydantic import BaseModel, Field


class CategorizeRequest(BaseModel):
    description: str = Field(min_length=1, max_length=500)
    merchant: str | None = Field(default=None, max_length=200)
    categories: list[str] = Field(default_factory=list)


class CategorizeResponse(BaseModel):
    category: str
    confidence: float
    method: str


class TransactionSample(BaseModel):
    transaction_date: date
    description: str = Field(max_length=500)
    merchant: str | None = Field(default=None, max_length=200)
    amount: Decimal = Field(gt=0, max_digits=19, decimal_places=4)
    direction: Literal["INCOME", "EXPENSE"]
    category: str = "Other"


class AnalysisRequest(BaseModel):
    transactions: list[TransactionSample] = Field(min_length=1, max_length=10000)


class ForecastRequest(BaseModel):
    monthly_expenses: list[float] = Field(min_length=1, max_length=60)
    category_history: dict[str, list[float]] = Field(default_factory=dict, max_length=20)


class AssistantContext(BaseModel):
    period: str = Field(max_length=80)
    currency: str = Field(default="INR", pattern=r"^[A-Z]{3}$")
    income: Decimal = Field(ge=0, max_digits=19, decimal_places=4)
    expenses: Decimal = Field(ge=0, max_digits=19, decimal_places=4)
    savings: Decimal = Field(max_digits=19, decimal_places=4)
    savings_rate: Decimal = Field(ge=-100, le=100, max_digits=6, decimal_places=2)
    total_balance: Decimal = Decimal("0")
    top_categories: list[dict[str, str]] = Field(default_factory=list, max_length=20)
    upcoming_payment_count: int = Field(default=0, ge=0, le=100)
    upcoming_payments: list[dict[str, str]] = Field(default_factory=list, max_length=12)
    budget_count: int = Field(default=0, ge=0, le=100)
    budgets: list[dict[str, str]] = Field(default_factory=list, max_length=12)
    monthly_subscription_cost: Decimal = Decimal("0")
    annual_subscription_cost: Decimal = Decimal("0")
    subscriptions: list[dict[str, str]] = Field(default_factory=list, max_length=12)
    savings_goals: list[dict[str, str]] = Field(default_factory=list, max_length=12)
    monthly_trend: list[dict[str, str]] = Field(default_factory=list, max_length=12)


class AssistantRequest(BaseModel):
    question: str = Field(min_length=1, max_length=1000)
    context: AssistantContext
    allow_external_processing: bool = False
