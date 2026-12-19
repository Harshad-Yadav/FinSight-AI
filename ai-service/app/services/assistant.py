from openai import AsyncOpenAI
from decimal import Decimal

from app.models import AssistantRequest
from app.settings import settings


def _format_amount(value, currency: str) -> str:
    amount = Decimal(str(value)).quantize(Decimal("0.01"))
    decimals = 0 if amount == amount.to_integral_value() else 2
    raw = f"{abs(amount):.{decimals}f}"
    whole, _, fraction = raw.partition(".")
    if len(whole) > 3:
        prefix, last = whole[:-3], whole[-3:]
        groups = []
        while prefix:
            groups.insert(0, prefix[-2:])
            prefix = prefix[:-2]
        whole = ",".join([*groups, last])
    symbol = "₹" if currency.upper() == "INR" else f"{currency.upper()} "
    return f"{'-' if amount < 0 else ''}{symbol}{whole}{'.' + fraction if fraction else ''}"


def _local_answer(request: AssistantRequest, context: dict) -> str:
    question = request.question.casefold()
    period = context["period"]
    currency = context["currency"]
    categories = context.get("top_categories", [])

    if any(word in question for word in ("hello", "hi ", "hey", "good morning", "good evening")):
        return "Hi! I’m FinSight. I can help you understand your spending, find ways to save, or answer general questions when chat mode is enabled. What would you like to know?"

    if "joke" in question or "make me laugh" in question:
        return "Why did the rupee bring a notebook? It wanted to keep better track of its cents!"

    if any(phrase in question for phrase in ("save money", "save more", "how can i save", "ways to save", "reduce my spending")):
        if categories:
            leader = categories[0]
            ten_percent = Decimal(str(leader["amount"])) * Decimal("0.10")
            matching_budget = next((b for b in context.get("budgets", []) if b.get("category", "").casefold() == leader["category"].casefold()), None)
            budget_tip = ""
            if matching_budget:
                budget_tip = f" Your current {leader['category']} budget has {_format_amount(matching_budget['remaining'], currency)} remaining."
            return (
                f"A practical place to start is {leader['category']}, your largest recorded spending category for {period} "
                f"({_format_amount(leader['amount'], currency)}). Reducing that category by 10% would free about "
                f"{_format_amount(ten_percent, currency)} this month. Try setting a realistic limit, reviewing that category's "
                f"largest purchases, and moving a fixed amount into savings on payday.{budget_tip} Start with a small reduction you can sustain; "
                "these are general suggestions based on category totals, not individual purchases."
            )
        return (
            "Start by reviewing one month of expenses, setting a limit for your largest flexible category, and scheduling a small "
            "automatic transfer to savings after payday. Add categorized transactions and I can tailor suggestions to your totals."
        )

    if any(word in question for word in ("biggest", "largest", "highest", "most", "top")) and any(
        word in question for word in ("spend", "spent", "expense", "category", "money")
    ):
        if not categories:
            return f"There are no categorized expenses for {period} yet, so I can’t identify your highest-spending category."
        leader = categories[0]
        return (
            f"Your highest-spending category for {period} is {leader['category']}, "
            f"at {_format_amount(leader['amount'], currency)} in recorded expenses."
        )

    if any(word in question for word in ("budget", "over budget", "budget left", "budget remaining")):
        budgets = context.get("budgets", [])
        if not budgets:
            return "You don’t have an active budget for this period yet. Create one under Budgets, then I can compare its limit with recorded spending."
        over = [b for b in budgets if Decimal(str(b["percent"])) >= 100]
        if any(word in question for word in ("over", "exceed", "limit")) and over:
            details = "; ".join(f"{b['category']}: {_format_amount(b['spent'], currency)} of {_format_amount(b['limit'], currency)}" for b in over[:4])
            return f"These active budgets have reached or passed their limits: {details}."
        details = "; ".join(f"{b['category']}: {_format_amount(b['spent'], currency)} of {_format_amount(b['limit'], currency)} ({b['percent']}% used, {_format_amount(b['remaining'], currency)} remaining)" for b in budgets[:5])
        return f"Your active budget progress is: {details}."

    if any(word in question for word in ("subscription", "subscriptions", "recurring charge", "renewal")):
        subscriptions = context.get("subscriptions", [])
        if not subscriptions:
            return "There are no active subscriptions recorded. Import transactions or add subscriptions to see their monthly cost and renewals here."
        details = "; ".join(f"{s['name']} { _format_amount(s['amount'], s['currency'])} {s['frequency'].lower()}" for s in subscriptions[:6])
        return f"You have {len(subscriptions)} active subscriptions costing about {_format_amount(context['monthly_subscription_cost'], currency)} per month ({_format_amount(context['annual_subscription_cost'], currency)} per year). {details}."

    if any(word in question for word in ("goal", "target", "saving for", "saved toward")):
        goals = context.get("savings_goals", [])
        if not goals:
            return "You don’t have a savings goal recorded yet. Add one under Savings Goals and I can track its target and progress."
        details = "; ".join(f"{g['name']}: {_format_amount(g['saved'], currency)} saved of {_format_amount(g['target'], currency)}" for g in goals[:5])
        return f"Your savings-goal progress is: {details}."

    if any(word in question for word in ("balance", "how much do i have", "account total")):
        return f"Your current calculated balance across active accounts is {_format_amount(context['total_balance'], currency)}. It uses each account’s opening balance plus its recorded transactions."

    if any(word in question for word in ("trend", "increasing", "increased", "decreasing", "compare months", "month over month")):
        trend = context.get("monthly_trend", [])
        if len(trend) >= 2:
            previous, latest = trend[-2], trend[-1]
            delta = Decimal(latest["expenses"]) - Decimal(previous["expenses"])
            direction = "increased" if delta > 0 else "decreased" if delta < 0 else "stayed the same"
            return f"Recorded expenses {direction} from {_format_amount(previous['expenses'], currency)} in {previous['month']} to {_format_amount(latest['expenses'], currency)} in {latest['month']} ({_format_amount(abs(delta), currency)} change)."
        return "There isn’t enough monthly transaction history to compare a spending trend yet."

    if any(word in question for word in ("income", "salary", "earned", "earnings")):
        return f"Your recorded income for {period} is {_format_amount(context['income'], currency)}."
    if any(word in question for word in ("saving", "saved", "savings rate")):
        return (
            f"Your recorded savings for {period} are {_format_amount(context['savings'], currency)} "
            f"({context['savings_rate']}% of income)."
        )
    if any(word in question for word in ("bill", "payment", "due")):
        payments = context.get("upcoming_payments", [])
        if not payments:
            return f"You have {context['upcoming_payment_count']} pending upcoming payments recorded, but no future-due payment details to list."
        details = "; ".join(f"{p['name']} {_format_amount(p['amount'], p['currency'])}, due {p['due_date']}" for p in payments[:5])
        return f"You have {context['upcoming_payment_count']} pending upcoming payments. The next ones are: {details}."
    if any(word in question for word in ("expense", "spent", "spending", "total")):
        return f"Your recorded expenses for {period} are {_format_amount(context['expenses'], currency)}."

    return (
        f"For {period}, your recorded income is {_format_amount(context['income'], currency)}, "
        f"expenses are {_format_amount(context['expenses'], currency)}, and savings are "
        f"{_format_amount(context['savings'], currency)} ({context['savings_rate']}%). "
        f"Your calculated active-account balance is {_format_amount(context['total_balance'], currency)}. "
        "Ask about spending categories, budgets, subscriptions, bills, savings goals, balances, or monthly trends."
    )


async def answer(request: AssistantRequest) -> dict:
    context = request.context.model_dump(mode="json")
    if not request.allow_external_processing or not settings.llm_enabled or not settings.llm_api_key:
        return {
            "answer": _local_answer(request, context),
            "source": "backend_calculated_context",
            "external_processing": False,
            "external_available": bool(settings.llm_enabled and settings.llm_api_key),
        }
    client = AsyncOpenAI(api_key=settings.llm_api_key, base_url=settings.llm_base_url)
    response = await client.chat.completions.create(
        model=settings.llm_model,
        messages=[
            {
                "role": "system",
                "content": (
                    "You are FinSight, a friendly, capable conversational assistant. Answer the user's question directly, including greetings, "
                    "general knowledge questions, harmless silly questions, and casual conversation. Do not force every answer to be about money. "
                    "For questions about this user's finances, use only the supplied backend-calculated aggregate context and summarized budgets, "
                    "goals, subscriptions, bills, and monthly totals; do not invent records, categories, or amounts. When offering savings ideas, "
                    "label them as suggestions and personalize only from supplied summaries. "
                    "If financial context is insufficient, say what is missing. Distinguish verified facts from general guidance. Do not provide "
                    "personalized investment, tax, or legal advice. Keep answers clear, natural, and concise."
                ),
            },
            {
                "role": "user",
                "content": f"Verified financial context: {context}\nUser question: {request.question}",
            },
        ],
    )
    return {"answer": response.choices[0].message.content or "I couldn't generate a response right now.", "source": "compatible_llm_with_backend_context", "external_processing": True, "external_available": True}

