from collections import defaultdict

from fastapi import Depends, FastAPI, File, Form, HTTPException, UploadFile
from fastapi.responses import JSONResponse

from app.models import AnalysisRequest, AssistantRequest, CategorizeRequest, ForecastRequest
from app.security import require_service_key
from app.services.anomaly import detect_anomalies
from app.services.assistant import answer
from app.services.categorizer import categorize
from app.services.forecast import forecast
from app.services.recurring import detect_recurring
from app.services.statements import parse_upload
from app.settings import settings

app = FastAPI(title="FinSight AI processing service", version="0.1.0")


@app.get("/health")
async def health():
    return {"status": "ok", "service": "finsight-ai"}


@app.post("/v1/categorize", dependencies=[Depends(require_service_key)])
async def categorize_transaction(request: CategorizeRequest):
    return categorize(request.description, request.merchant, request.categories)


@app.post("/v1/anomalies", dependencies=[Depends(require_service_key)])
async def anomalies(request: AnalysisRequest):
    rows = [item.model_dump() for item in request.transactions]
    return {"anomalies": detect_anomalies(rows)}


@app.post("/v1/recurring", dependencies=[Depends(require_service_key)])
async def recurring(request: AnalysisRequest):
    return {"candidates": detect_recurring([item.model_dump() for item in request.transactions])}


@app.post("/v1/forecast", dependencies=[Depends(require_service_key)])
async def spending_forecast(request: ForecastRequest):
    return forecast(request.monthly_expenses, request.category_history)


@app.post("/v1/statements/parse", dependencies=[Depends(require_service_key)])
async def analyze_statement(file: UploadFile = File(...), password: str | None = Form(default=None)):
    transactions = await parse_upload(file, password)
    return {"transactions": transactions, "count": len(transactions), "raw_file_retained": False,
            "review_required": True, "message": "Review extracted rows and possible duplicates before import."}


@app.post("/v1/assistant/respond", dependencies=[Depends(require_service_key)])
async def assistant(request: AssistantRequest):
    if len(request.context.top_categories) > 5:
        raise HTTPException(status_code=422, detail="Only aggregate category totals are accepted.")
    return await answer(request)


@app.exception_handler(Exception)
async def generic_error_handler(_, exc: Exception):
    return JSONResponse(status_code=500, content={"detail": "AI processing could not be completed."})
