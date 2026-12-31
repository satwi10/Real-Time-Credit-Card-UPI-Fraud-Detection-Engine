"""Isolated FastAPI ML scoring microservice for PROJECT 087."""

from __future__ import annotations

import json
import logging
import os
import time
import uuid
from pathlib import Path
from typing import Optional

import joblib
import pandas as pd
from fastapi import FastAPI, HTTPException, Request
from opentelemetry import trace
from pydantic import BaseModel, ConfigDict, Field, field_validator

from features import build_reason_clues, prepare_features

OTEL_SERVICE_NAME = os.getenv("OTEL_SERVICE_NAME", "ml-service")
OTEL_EXPORTER_OTLP_ENDPOINT = os.getenv("OTEL_EXPORTER_OTLP_ENDPOINT", "")

logging.basicConfig(level=logging.INFO, format="%(message)s")
logger = logging.getLogger(OTEL_SERVICE_NAME)
tracer = trace.get_tracer(OTEL_SERVICE_NAME)

ARTIFACTS_DIR = Path(__file__).resolve().parent / "artifacts"
MODEL_PATH = ARTIFACTS_DIR / "fraud_xgb_pipeline.joblib"
META_PATH = ARTIFACTS_DIR / "model_metadata.json"

app = FastAPI(title="PROJECT 087 ML Scoring Service", version="1.0.0")

_pipeline = None
_model_version = "xgb-v1.0"


def _load_artifacts() -> None:
    global _pipeline, _model_version
    if MODEL_PATH.exists():
        _pipeline = joblib.load(MODEL_PATH)
    if META_PATH.exists():
        meta = json.loads(META_PATH.read_text(encoding="utf-8"))
        _model_version = str(meta.get("model_version", "xgb-v1.0"))


_load_artifacts()


@app.middleware("http")
async def request_context_middleware(request: Request, call_next):
    """Propagate request_id and traceparent headers with structured logging."""
    request_id = request.headers.get("X-Request-Id") or f"req-{uuid.uuid4().hex[:12]}"
    traceparent = request.headers.get("traceparent", "")
    start = time.perf_counter()

    with tracer.start_as_current_span(f"{request.method} {request.url.path}"):
        response = await call_next(request)

    duration_ms = round((time.perf_counter() - start) * 1000.0, 2)
    response.headers["X-Request-Id"] = request_id
    if traceparent:
        response.headers["traceparent"] = traceparent

    log_payload = {
        "service": OTEL_SERVICE_NAME,
        "request_id": request_id,
        "traceparent": traceparent or None,
        "otel_configured": bool(OTEL_EXPORTER_OTLP_ENDPOINT),
        "method": request.method,
        "path": request.url.path,
        "status_code": response.status_code,
        "duration_ms": duration_ms,
    }
    logger.info(json.dumps(log_payload))
    return response


class TransactionFeaturesRequest(BaseModel):
    model_config = ConfigDict(extra="ignore")

    channel: str = Field(..., description="CARD or UPI")
    amount: float = Field(..., gt=0, description="Transaction amount (> 0)")
    merchant_category: str = Field(..., min_length=1, description="Merchant category")
    hour_of_day: int = Field(..., ge=0, le=23, description="Hour of day (0-23)")
    is_night: int = Field(..., ge=0, le=1)
    txn_velocity_1h: int = Field(..., ge=0)
    small_txn_count_10m: int = Field(..., ge=0)
    avg_amount_30d: float = Field(..., ge=0)
    is_new_payee: int = Field(..., ge=0, le=1)
    is_new_device: int = Field(..., ge=0, le=1)
    is_remote_app: int = Field(..., ge=0, le=1)
    is_prepaid_card: int = Field(..., ge=0, le=1)
    location_mismatch: int = Field(..., ge=0, le=1)
    shared_ip_flag: int = Field(..., ge=0, le=1)
    old_balance: Optional[float] = Field(default=None, ge=0)
    new_balance: Optional[float] = Field(default=None, ge=0)
    recent_inbound_credit: int = Field(default=0, ge=0, le=1)

    @field_validator("channel")
    @classmethod
    def validate_channel(cls, v: str) -> str:
        norm = v.strip().upper()
        if norm not in ("CARD", "UPI"):
            raise ValueError("channel must be 'CARD' or 'UPI'")
        return norm

    @field_validator("merchant_category")
    @classmethod
    def validate_merchant_category(cls, v: str) -> str:
        norm = v.strip().upper()
        if not norm:
            raise ValueError("merchant_category must not be blank")
        return norm


class PredictResponse(BaseModel):
    modelVersion: str
    mlProbability: float
    topReasons: list[str]


@app.get("/health")
def health() -> dict[str, str]:
    if _pipeline is None:
        _load_artifacts()
    status = "UP" if _pipeline is not None else "DEGRADED_MODEL_NOT_LOADED"
    return {
        "status": status,
        "modelVersion": _model_version,
    }


@app.post("/predict", response_model=PredictResponse)
def predict(payload: TransactionFeaturesRequest) -> PredictResponse:
    if _pipeline is None:
        _load_artifacts()
    if _pipeline is None:
        raise HTTPException(status_code=503, detail="ML model artifact is not loaded")

    row_dict = payload.model_dump()
    df_input = pd.DataFrame([row_dict])
    X = prepare_features(df_input)
    prob = float(_pipeline.predict_proba(X)[0, 1])
    prob = max(0.0, min(1.0, prob))
    reasons = build_reason_clues(row_dict, prob)

    return PredictResponse(
        modelVersion=_model_version,
        mlProbability=round(prob, 6),
        topReasons=reasons,
    )
