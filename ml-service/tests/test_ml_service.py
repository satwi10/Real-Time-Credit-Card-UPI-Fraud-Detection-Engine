"""Pytest suite for PROJECT 087 ML scoring service and leakage guard."""

import pandas as pd
from fastapi.testclient import TestClient

from app import app
from features import LEAKAGE_COLS, prepare_features

client = TestClient(app)


def _base_upi_payload() -> dict:
    return {
        "channel": "UPI",
        "amount": 16381.8,
        "merchant_category": "P2P_TRANSFER",
        "hour_of_day": 13,
        "is_night": 0,
        "txn_velocity_1h": 3,
        "small_txn_count_10m": 0,
        "avg_amount_30d": 775.95,
        "is_new_payee": 1,
        "is_new_device": 0,
        "is_remote_app": 0,
        "is_prepaid_card": 0,
        "location_mismatch": 0,
        "shared_ip_flag": 0,
        "old_balance": 85456.61,
        "new_balance": 69074.81,
        "recent_inbound_credit": 1,
    }


def _base_card_payload() -> dict:
    return {
        "channel": "CARD",
        "amount": 1530.25,
        "merchant_category": "TRAVEL",
        "hour_of_day": 7,
        "is_night": 0,
        "txn_velocity_1h": 2,
        "small_txn_count_10m": 0,
        "avg_amount_30d": 1348.76,
        "is_new_payee": 0,
        "is_new_device": 0,
        "is_remote_app": 0,
        "is_prepaid_card": 0,
        "location_mismatch": 0,
        "shared_ip_flag": 0,
        "old_balance": None,
        "new_balance": None,
        "recent_inbound_credit": 0,
    }


def test_health_endpoint():
    resp = client.get(
        "/health",
        headers={"X-Request-Id": "req-test-123", "traceparent": "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"},
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "UP"
    assert body["modelVersion"] == "xgb-v1.0"
    assert resp.headers["X-Request-Id"] == "req-test-123"
    assert resp.headers["traceparent"].startswith("00-")


def test_predict_valid_card():
    resp = client.post("/predict", json=_base_card_payload())
    assert resp.status_code == 200
    body = resp.json()
    assert body["modelVersion"] == "xgb-v1.0"
    assert 0.0 <= body["mlProbability"] <= 1.0
    assert isinstance(body["topReasons"], list) and len(body["topReasons"]) >= 1


def test_predict_valid_upi():
    resp = client.post("/predict", json=_base_upi_payload())
    assert resp.status_code == 200
    body = resp.json()
    assert body["modelVersion"] == "xgb-v1.0"
    assert 0.0 <= body["mlProbability"] <= 1.0
    assert body["mlProbability"] > 0.5


def test_predict_cold_start_zero_avg_amount():
    payload = _base_card_payload()
    payload["avg_amount_30d"] = 0.0
    payload["is_new_payee"] = 1
    resp = client.post("/predict", json=payload)
    assert resp.status_code == 200
    body = resp.json()
    assert 0.0 <= body["mlProbability"] <= 1.0


def test_predict_unknown_merchant_category_fallback():
    payload = _base_card_payload()
    payload["merchant_category"] = "BRAND_NEW_UNSEEN_CATEGORY"
    resp = client.post("/predict", json=payload)
    assert resp.status_code == 200
    body = resp.json()
    assert 0.0 <= body["mlProbability"] <= 1.0


def test_predict_invalid_negative_amount_returns_422():
    payload = _base_card_payload()
    payload["amount"] = -10.0
    resp = client.post("/predict", json=payload)
    assert resp.status_code == 422


def test_predict_invalid_hour_returns_422():
    payload = _base_card_payload()
    payload["hour_of_day"] = 24
    resp = client.post("/predict", json=payload)
    assert resp.status_code == 422


def test_leakage_guard_excludes_ids_and_labels():
    raw_row = _base_upi_payload()
    raw_row.update(
        {
            "txn_id": "TXN999999",
            "timestamp": "2026-12-31T10:00:00",
            "sender_id": "USR0001",
            "receiver_id": "fraud_vpa@upi",
            "is_fraud": 1,
            "scenario_tag": "UPI_REFUND_TRICK",
        }
    )
    X = prepare_features(pd.DataFrame([raw_row]))
    for forbidden in LEAKAGE_COLS:
        assert forbidden not in X.columns
