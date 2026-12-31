"""Shared feature preparation and leakage-guard definitions for PROJECT 087."""

import pandas as pd

LEAKAGE_COLS = [
    "txn_id",
    "timestamp",
    "sender_id",
    "receiver_id",
    "is_fraud",
    "scenario_tag",
]

CATEGORICAL_FEATURES = [
    "channel",
    "merchant_category",
]

NUMERIC_FEATURES = [
    "amount",
    "hour_of_day",
    "is_night",
    "txn_velocity_1h",
    "small_txn_count_10m",
    "avg_amount_30d",
    "is_new_payee",
    "is_new_device",
    "is_remote_app",
    "is_prepaid_card",
    "location_mismatch",
    "shared_ip_flag",
    "old_balance",
    "new_balance",
    "recent_inbound_credit",
    "amount_to_avg_ratio",
    "balance_drain_ratio",
    "has_balance_info",
]

ALL_MODEL_FEATURES = CATEGORICAL_FEATURES + NUMERIC_FEATURES


def prepare_features(df: pd.DataFrame) -> pd.DataFrame:
    """Drop leakage columns and build clean, divide-by-zero-safe model features."""
    work = df.drop(columns=[c for c in LEAKAGE_COLS if c in df.columns], errors="ignore").copy()

    # CARD rows intentionally have empty old_balance / new_balance
    for col in ("old_balance", "new_balance"):
        if col not in work.columns:
            work[col] = 0.0
        work[col] = pd.to_numeric(work[col], errors="coerce").fillna(0.0)

    work["amount"] = pd.to_numeric(work["amount"], errors="coerce").fillna(0.0)
    work["avg_amount_30d"] = pd.to_numeric(work["avg_amount_30d"], errors="coerce").fillna(0.0)

    # Safe ratio features (never divide by zero on cold-start or CARD rows)
    work["amount_to_avg_ratio"] = 0.0
    avg_pos = work["avg_amount_30d"] > 0
    work.loc[avg_pos, "amount_to_avg_ratio"] = (
        work.loc[avg_pos, "amount"] / work.loc[avg_pos, "avg_amount_30d"]
    )

    work["balance_drain_ratio"] = 0.0
    upi_bal_pos = (work["channel"] == "UPI") & (work["old_balance"] > 0)
    work.loc[upi_bal_pos, "balance_drain_ratio"] = (
        work.loc[upi_bal_pos, "amount"] / work.loc[upi_bal_pos, "old_balance"]
    )

    work["has_balance_info"] = (work["old_balance"] > 0).astype(int)

    for col in NUMERIC_FEATURES:
        if col not in work.columns:
            work[col] = 0.0
        work[col] = pd.to_numeric(work[col], errors="coerce").fillna(0.0)

    for col in CATEGORICAL_FEATURES:
        work[col] = work[col].astype(str).str.strip().str.upper()

    return work[ALL_MODEL_FEATURES]


def build_reason_clues(row: dict, ml_prob: float) -> list[str]:
    """Generate plain-English risk/context clues for a single scored transaction."""
    reasons: list[str] = []
    amount = float(row.get("amount", 0.0) or 0.0)
    avg_30d = float(row.get("avg_amount_30d", 0.0) or 0.0)
    old_bal = float(row.get("old_balance", 0.0) or 0.0)
    channel = str(row.get("channel", "")).upper()
    category = str(row.get("merchant_category", "")).upper()

    if int(row.get("is_remote_app", 0)) == 1 and int(row.get("is_new_device", 0)) == 1:
        reasons.append("Screen-sharing app active on an unfamiliar device")
    elif int(row.get("is_new_device", 0)) == 1:
        reasons.append("Payment initiated from a new or unrecognized device")

    if channel == "UPI" and old_bal > 0 and (amount / old_bal) >= 0.85:
        reasons.append("UPI payment drains 85% or more of available balance")

    if int(row.get("recent_inbound_credit", 0)) == 1 and int(row.get("is_new_payee", 0)) == 1:
        reasons.append("Outbound transfer to a new payee right after an inbound credit")

    if int(row.get("small_txn_count_10m", 0)) >= 3 and amount <= 100:
        reasons.append("Multiple tiny card-testing attempts within 10 minutes")

    if int(row.get("location_mismatch", 0)) == 1:
        reasons.append("Country mismatch or impossible travel detected")

    if avg_30d > 0 and amount > avg_30d * 5.0:
        reasons.append("Amount is more than 5x higher than the user's 30-day average")

    if int(row.get("is_night", 0)) == 1 and amount > 15000:
        reasons.append("Large transaction made late at night (12 AM - 5:59 AM)")

    if int(row.get("txn_velocity_1h", 0)) >= 5:
        reasons.append("High transaction velocity (5+ payments in the last hour)")

    if int(row.get("is_new_payee", 0)) == 1 and category in {"CRYPTO", "UNKNOWN_QR", "ELECTRONICS", "GIFT_CARD"}:
        reasons.append(f"High-risk merchant category ({category}) with a new payee")

    if int(row.get("is_prepaid_card", 0)) == 1:
        reasons.append("Prepaid card used for the transaction")

    if not reasons:
        if ml_prob >= 0.50:
            reasons.append("Combined transaction pattern closely matches known fraud profiles")
        else:
            reasons.append("No major fraud risk signals detected")

    return reasons[:4]
