"""Train XGBoost fraud model and compare Rules vs ML vs Hybrid on the 30% test split."""

from __future__ import annotations

import json
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
from sklearn.compose import ColumnTransformer
from sklearn.metrics import average_precision_score, brier_score_loss
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder
from xgboost import XGBClassifier

from features import (
    ALL_MODEL_FEATURES,
    CATEGORICAL_FEATURES,
    NUMERIC_FEATURES,
    prepare_features,
)

MODEL_VERSION = "xgb-v1.0"
RANDOM_STATE = 42

ROOT_DIR = Path(__file__).resolve().parent.parent
DATA_PATH = ROOT_DIR / "data" / "raw" / "transactions_synthetic.csv"
ARTIFACTS_DIR = Path(__file__).resolve().parent / "artifacts"
REPORT_PATH = ROOT_DIR / "docs" / "ML_COMPARISON_RESULTS.txt"


def evaluate_java_rules_row(row: pd.Series) -> tuple[int, str, list[str]]:
    """Exact Python replica of baseline-java/RulesEngineService.java for offline comparison."""
    score = 0
    reasons: list[str] = []

    amount = float(row["amount"])
    avg_30d = float(row["avg_amount_30d"]) if pd.notna(row["avg_amount_30d"]) else 0.0
    old_bal = float(row["old_balance"]) if pd.notna(row["old_balance"]) else 0.0
    channel = str(row["channel"])
    category = str(row["merchant_category"])

    if int(row["is_night"]) == 1 and amount > 15000:
        score += 40
        reasons.append("HIGH_NIGHT_AMOUNT")

    if int(row["txn_velocity_1h"]) >= 5:
        score += 35
        reasons.append("HIGH_VELOCITY_1H")

    if avg_30d > 0 and amount > avg_30d * 5.0 and amount > 5000:
        score += 30
        reasons.append("AMOUNT_SPIKE_VS_AVG")

    if channel == "UPI" and old_bal > 0 and (amount / old_bal) >= 0.85:
        score += 45
        reasons.append("UPI_BALANCE_DRAIN")

    if int(row["small_txn_count_10m"]) >= 3 and amount <= 100:
        score += 50
        reasons.append("CARD_TESTING_PROBE")

    if int(row["is_remote_app"]) == 1 and int(row["is_new_device"]) == 1:
        score += 50
        reasons.append("REMOTE_APP_NEW_DEVICE")

    if int(row["location_mismatch"]) == 1 and amount > 3000:
        score += 35
        reasons.append("LOCATION_MISMATCH_HIGH")

    if category in ("CRYPTO", "UNKNOWN_QR") and int(row["is_new_payee"]) == 1 and amount > 5000:
        score += 35
        reasons.append("RISKY_CATEGORY_NEW_PAYEE")

    score = min(score, 100)
    if score < 35:
        decision = "APPROVE"
    elif score < 75:
        decision = "FLAG_FOR_REVIEW"
    else:
        decision = "HOLD_HIGH_RISK"

    return score, decision, reasons


def compute_binary_metrics(y_true: np.ndarray, y_pred: np.ndarray, y_prob: np.ndarray) -> dict[str, float | int]:
    tp = int(((y_true == 1) & (y_pred == 1)).sum())
    fn = int(((y_true == 1) & (y_pred == 0)).sum())
    fp = int(((y_true == 0) & (y_pred == 1)).sum())
    tn = int(((y_true == 0) & (y_pred == 0)).sum())
    precision = tp / (tp + fp) if (tp + fp) > 0 else 0.0
    recall = tp / (tp + fn) if (tp + fn) > 0 else 0.0
    pr_auc = float(average_precision_score(y_true, y_prob))
    brier = float(brier_score_loss(y_true, np.clip(y_prob, 0.0, 1.0)))
    return {
        "tp": tp,
        "fn": fn,
        "fp": fp,
        "tn": tn,
        "precision": precision,
        "recall": recall,
        "pr_auc": pr_auc,
        "brier": brier,
    }


def scenario_breakdown(df_eval: pd.DataFrame, y_pred: np.ndarray) -> tuple[dict[str, int], dict[str, int]]:
    missed: dict[str, int] = {}
    false_alarms: dict[str, int] = {}
    for actual, pred, tag in zip(df_eval["is_fraud"].to_numpy(), y_pred, df_eval["scenario_tag"].to_numpy()):
        if actual == 1 and pred == 0:
            missed[tag] = missed.get(tag, 0) + 1
        elif actual == 0 and pred == 1:
            false_alarms[tag] = false_alarms.get(tag, 0) + 1
    missed = dict(sorted(missed.items(), key=lambda x: (-x[1], x[0])))
    false_alarms = dict(sorted(false_alarms.items(), key=lambda x: (-x[1], x[0])))
    return missed, false_alarms


def format_metrics_block(name: str, m: dict[str, float | int]) -> list[str]:
    return [
        f"--- {name} ---",
        f"Caught Fraud (TP) : {m['tp']}",
        f"Missed Fraud (FN) : {m['fn']}",
        f"False Alarms (FP) : {m['fp']}",
        f"Normal OK    (TN) : {m['tn']}",
        f"Precision         : {m['precision'] * 100:.2f}%",
        f"Recall            : {m['recall'] * 100:.2f}%",
        f"PR-AUC (Avg Prec) : {m['pr_auc']:.4f}",
        f"Brier Score       : {m['brier']:.4f}",
    ]


def main() -> None:
    df = pd.read_csv(DATA_PATH)
    X_all = prepare_features(df)
    y_all = df["is_fraud"].astype(int)

    indices = np.arange(len(df))
    train_idx, test_idx = train_test_split(
        indices,
        test_size=0.30,
        stratify=y_all,
        random_state=RANDOM_STATE,
    )

    X_train = X_all.iloc[train_idx].reset_index(drop=True)
    y_train = y_all.iloc[train_idx].reset_index(drop=True)
    X_test = X_all.iloc[test_idx].reset_index(drop=True)
    y_test = y_all.iloc[test_idx].to_numpy()
    df_test = df.iloc[test_idx].reset_index(drop=True)

    preprocessor = ColumnTransformer(
        transformers=[
            ("cat", OneHotEncoder(handle_unknown="ignore"), CATEGORICAL_FEATURES),
            ("num", "passthrough", NUMERIC_FEATURES),
        ]
    )

    clf = XGBClassifier(
        n_estimators=200,
        max_depth=4,
        learning_rate=0.08,
        subsample=0.9,
        colsample_bytree=0.9,
        eval_metric="logloss",
        random_state=RANDOM_STATE,
        n_jobs=4,
    )

    pipeline = Pipeline(
        steps=[
            ("preprocessor", preprocessor),
            ("classifier", clf),
        ]
    )
    pipeline.fit(X_train, y_train)

    # Save trained model and metadata
    ARTIFACTS_DIR.mkdir(parents=True, exist_ok=True)
    model_path = ARTIFACTS_DIR / "fraud_xgb_pipeline.joblib"
    meta_path = ARTIFACTS_DIR / "model_metadata.json"
    joblib.dump(pipeline, model_path)

    metadata = {
        "model_version": MODEL_VERSION,
        "random_state": RANDOM_STATE,
        "train_rows": int(len(X_train)),
        "test_rows": int(len(X_test)),
        "features": ALL_MODEL_FEATURES,
        "categorical_features": CATEGORICAL_FEATURES,
        "numeric_features": NUMERIC_FEATURES,
    }
    meta_path.write_text(json.dumps(metadata, indent=2), encoding="utf-8")

    # 1. Rules Baseline on the exact 1,500 test rows
    rule_scores = np.array([evaluate_java_rules_row(row)[0] for _, row in df_test.iterrows()], dtype=float)
    rule_probs = rule_scores / 100.0
    rule_preds = (rule_scores >= 35).astype(int)

    # 2. ML-only on the exact 1,500 test rows (threshold 0.50)
    ml_probs = pipeline.predict_proba(X_test)[:, 1]
    ml_preds = (ml_probs >= 0.50).astype(int)

    # 3. Hybrid (0.40 * rule_score + 0.60 * ml_prob * 100), flagged at >= 35
    hybrid_scores = 0.40 * rule_scores + 0.60 * (ml_probs * 100.0)
    hybrid_probs = hybrid_scores / 100.0
    hybrid_preds = (hybrid_scores >= 35.0).astype(int)

    models = [
        ("Rules Baseline (score >= 35)", rule_preds, rule_probs),
        ("ML-only XGBoost (prob >= 0.50)", ml_preds, ml_probs),
        ("Hybrid (0.40*Rules + 0.60*ML*100 >= 35)", hybrid_preds, hybrid_probs),
    ]

    lines: list[str] = []
    lines.append("=== PROJECT 087: OFFLINE MODEL COMPARISON (30% STRATIFIED TEST SPLIT) ===")
    lines.append(f"Model Version : {MODEL_VERSION}")
    lines.append(f"Train Rows    : {len(X_train)} (Fraud={int(y_train.sum())})")
    lines.append(f"Test Rows     : {len(X_test)} (Fraud={int(y_test.sum())}, Normal={int((y_test == 0).sum())})")
    lines.append("")

    for label, preds, probs in models:
        metrics = compute_binary_metrics(y_test, preds, probs)
        lines.extend(format_metrics_block(label, metrics))
        missed, fa = scenario_breakdown(df_test, preds)
        lines.append(f"Missed frauds by scenario : {missed}")
        lines.append(f"False alarms by scenario  : {fa}")
        lines.append("")

    lines.append("=== CHANNEL SLICE METRICS (TEST SPLIT: CARD vs UPI) ===")
    for channel_name in ("CARD", "UPI"):
        mask = (df_test["channel"] == channel_name).to_numpy()
        y_ch = y_test[mask]
        lines.append(f"\n[Channel: {channel_name} | Rows={int(mask.sum())} | Fraud={int(y_ch.sum())}]")
        for label, preds, probs in models:
            m_ch = compute_binary_metrics(y_ch, preds[mask], probs[mask])
            lines.append(
                f"  {label:42s} | TP={m_ch['tp']:2d} FN={m_ch['fn']:2d} FP={m_ch['fp']:2d} TN={m_ch['tn']:4d} | "
                f"Prec={m_ch['precision']*100:6.2f}% Rec={m_ch['recall']*100:6.2f}% PR-AUC={m_ch['pr_auc']:.4f} Brier={m_ch['brier']:.4f}"
            )

    report_text = "\n".join(lines) + "\n"
    REPORT_PATH.write_text(report_text, encoding="utf-8")
    print(report_text)


if __name__ == "__main__":
    main()
