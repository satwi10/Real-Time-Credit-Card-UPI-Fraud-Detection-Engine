import csv
import random
from datetime import datetime, timedelta
from pathlib import Path

# Fixed seed = same "fake" random numbers every time (like Java: new Random(42))
random.seed(42)

OUTPUT_DIR = Path("data/raw")
OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

FIELDNAMES = [
    "txn_id", "timestamp", "channel", "sender_id", "receiver_id",
    "amount", "merchant_category", "hour_of_day", "is_night",
    "txn_velocity_1h", "small_txn_count_10m", "avg_amount_30d",
    "is_new_payee", "is_new_device", "is_remote_app", "is_prepaid_card",
    "location_mismatch", "shared_ip_flag", "old_balance", "new_balance",
    "recent_inbound_credit", "is_fraud", "scenario_tag"
]

BASE_DATE = datetime(2026, 12, 31, 0, 0, 0)
NORMAL_CATS = ["GROCERY", "FOOD", "UTILITY", "TRAVEL", "P2P_TRANSFER"]


def make_timestamp(hour: int) -> str:
    days_ago = random.randint(0, 29)
    dt = BASE_DATE - timedelta(days=days_ago)
    # Use 0 only for building the timestamp of invalid test rows (like hour=25)
    safe_hour = hour if 0 <= hour <= 23 else 0
    dt = dt.replace(hour=safe_hour, minute=random.randint(0, 59), second=random.randint(0, 59))
    return dt.isoformat()


def make_balances(channel: str, amount: float, drain: bool = False):
    if channel == "CARD":
        # Empty values for cards (merchants cannot see cardholder's bank balance)
        return "", ""
    if drain:
        # Payment wipes out 90% to 99% of account balance
        old_bal = round(amount / random.uniform(0.90, 0.99), 2)
    else:
        old_bal = round(amount + random.uniform(1000, 80000), 2)
    new_bal = round(max(0.0, old_bal - amount), 2)
    return old_bal, new_bal


def build_row(
    channel, amount, category, hour, velocity=1, small_10m=0, avg_30d=1500.0,
    new_payee=0, new_device=0, remote_app=0, prepaid=0, loc_mismatch=0,
    shared_ip=0, drain=False, inbound_credit=0, is_fraud=0, tag="NORMAL",
    txn_id="PENDING", sender_id=None, receiver_id=None
):
    old_bal, new_bal = make_balances(channel, amount, drain=drain)
    if sender_id is None:
        sender_id = f"USR{random.randint(1, 500):04d}"
    if receiver_id is None:
        suffix = "@upi" if channel == "UPI" else ""
        prefix = "new_" if new_payee else "mrc_"
        receiver_id = f"{prefix}{category.lower()}_{random.randint(1, 80)}{suffix}"

    return {
        "txn_id": txn_id,
        "timestamp": make_timestamp(hour),
        "channel": channel,
        "sender_id": sender_id,
        "receiver_id": receiver_id,
        "amount": round(amount, 2),
        "merchant_category": category,
        "hour_of_day": hour,
        "is_night": 1 if hour < 6 else 0,
        "txn_velocity_1h": velocity,
        "small_txn_count_10m": small_10m,
        "avg_amount_30d": round(avg_30d, 2),
        "is_new_payee": new_payee,
        "is_new_device": new_device,
        "is_remote_app": remote_app,
        "is_prepaid_card": prepaid if channel == "CARD" else 0,
        "location_mismatch": loc_mismatch,
        "shared_ip_flag": shared_ip,
        "old_balance": old_bal,
        "new_balance": new_bal,
        "recent_inbound_credit": inbound_credit,
        "is_fraud": is_fraud,
        "scenario_tag": tag,
    }


def make_normal_row():
    channel = random.choice(["CARD", "UPI"])
    category = random.choice(NORMAL_CATS)
    # Mostly daytime payments, with a small chance of late-night normal payments
    hour = random.randint(0, 5) if random.random() < 0.08 else random.randint(7, 23)
    avg_30d = round(random.uniform(400, 4500), 2)
    # Occasional larger genuine purchase creates realistic noise for rules to handle
    amount = random.uniform(2500, 14000) if random.random() < 0.12 else random.uniform(80, 3200)
    velocity = random.choice([2, 3]) if random.random() < 0.12 else 1
    return build_row(
        channel=channel,
        amount=amount,
        category=category,
        hour=hour,
        velocity=velocity,
        avg_30d=avg_30d,
        new_payee=1 if random.random() < 0.15 else 0,
        prepaid=1 if (channel == "CARD" and random.random() < 0.05) else 0,
        shared_ip=1 if random.random() < 0.10 else 0,
        is_fraud=0,
        tag="NORMAL",
    )


def make_edge_false_alarm(tag=None):
    tags = [
        "EDGE_SHARED_IP", "EDGE_REAL_TRAVEL_FEE",
        "EDGE_FESTIVAL_SPLIT", "EDGE_PREPAID_GIFT", "EDGE_COLD_START"
    ]
    chosen = tag or random.choice(tags)
    if chosen == "EDGE_SHARED_IP":
        return build_row(
            random.choice(["CARD", "UPI"]), random.uniform(250, 2800),
            "GROCERY", random.randint(9, 21), velocity=random.randint(3, 6),
            shared_ip=1, avg_30d=random.uniform(800, 2500), is_fraud=0, tag=chosen
        )
    if chosen == "EDGE_REAL_TRAVEL_FEE":
        cat = random.choice(["TRAVEL", "HOSPITAL", "EDUCATION"])
        return build_row(
            random.choice(["CARD", "UPI"]), random.uniform(22000, 65000),
            cat, random.choice([1, 2, 3, 11, 15, 20]), velocity=1,
            avg_30d=random.uniform(3000, 10000),
            loc_mismatch=1 if cat == "TRAVEL" else 0, is_fraud=0, tag=chosen
        )
    if chosen == "EDGE_FESTIVAL_SPLIT":
        return build_row(
            "UPI", random.uniform(200, 2500),
            random.choice(["P2P_TRANSFER", "FOOD"]), random.randint(18, 22),
            velocity=random.randint(4, 7), avg_30d=random.uniform(700, 2200),
            is_fraud=0, tag=chosen
        )
    if chosen == "EDGE_PREPAID_GIFT":
        return build_row(
            "CARD", random.uniform(500, 4000), "GIFT_CARD", random.randint(10, 21),
            prepaid=1, avg_30d=random.uniform(1000, 3000), is_fraud=0, tag=chosen
        )
    # EDGE_COLD_START: brand-new user with avg_amount_30d = 0
    return build_row(
        random.choice(["CARD", "UPI"]), random.uniform(300, 3500),
        random.choice(["GROCERY", "FOOD", "UTILITY"]), random.randint(9, 21),
        avg_30d=0.0, new_payee=1, is_fraud=0, tag="EDGE_COLD_START"
    )


def make_fraud_row(tag=None):
    tags = [
        "CARD_TESTING", "IMPOSSIBLE_TRAVEL", "COUNTRY_MISMATCH_PREPAID",
        "MIDNIGHT_SPLURGE", "RISKY_MERCHANT", "UPI_NEW_PAYEE_HIGH",
        "UPI_BALANCE_DRAIN", "UPI_QR_SCAM", "UPI_ATO_SCREENSHARE",
        "UPI_MULE_CHAIN", "UPI_REFUND_TRICK"
    ]
    chosen = tag or random.choice(tags)

    if chosen == "CARD_TESTING":
        return build_row(
            "CARD", random.uniform(10, 50), "ELECTRONICS", random.randint(0, 23),
            velocity=random.randint(4, 10), small_10m=random.randint(3, 8),
            new_payee=1, avg_30d=random.uniform(800, 3000), is_fraud=1, tag=chosen
        )
    if chosen == "IMPOSSIBLE_TRAVEL":
        return build_row(
            "CARD", random.uniform(4000, 35000), "TRAVEL", random.randint(0, 23),
            velocity=random.randint(2, 4), loc_mismatch=1,
            new_device=random.choice([0, 1]), avg_30d=random.uniform(1000, 3500),
            is_fraud=1, tag=chosen
        )
    if chosen == "COUNTRY_MISMATCH_PREPAID":
        return build_row(
            "CARD", random.uniform(3000, 25000), "ELECTRONICS", random.randint(0, 23),
            velocity=random.randint(2, 6), prepaid=1, loc_mismatch=1,
            new_payee=1, avg_30d=random.uniform(700, 2500), is_fraud=1, tag=chosen
        )
    if chosen == "MIDNIGHT_SPLURGE":
        return build_row(
            "CARD", random.uniform(35000, 90000), random.choice(["ELECTRONICS", "TRAVEL"]),
            random.randint(1, 4), velocity=random.randint(1, 3), new_payee=1,
            avg_30d=random.uniform(500, 2500), is_fraud=1, tag=chosen
        )
    if chosen == "RISKY_MERCHANT":
        return build_row(
            "CARD", random.uniform(15000, 65000), random.choice(["CRYPTO", "ELECTRONICS"]),
            random.randint(0, 23), velocity=random.randint(1, 4), new_payee=1,
            new_device=random.choice([0, 1]), avg_30d=random.uniform(600, 3000),
            is_fraud=1, tag=chosen
        )
    if chosen == "UPI_NEW_PAYEE_HIGH":
        return build_row(
            "UPI", random.uniform(10500, 60000), "P2P_TRANSFER",
            random.choice([0, 1, 2, 3, 4, 22, 23]), velocity=random.randint(1, 3),
            new_payee=1, avg_30d=random.uniform(400, 3000), is_fraud=1, tag=chosen
        )
    if chosen == "UPI_BALANCE_DRAIN":
        return build_row(
            "UPI", random.uniform(12000, 75000), "P2P_TRANSFER", random.randint(0, 23),
            new_payee=1, new_device=random.choice([0, 1]), drain=True,
            avg_30d=random.uniform(500, 2800), is_fraud=1, tag=chosen
        )
    if chosen == "UPI_QR_SCAM":
        return build_row(
            "UPI", random.uniform(5000, 35000), "UNKNOWN_QR", random.randint(8, 23),
            velocity=random.randint(1, 3), new_payee=1,
            avg_30d=random.uniform(500, 2200), is_fraud=1, tag=chosen
        )
    if chosen == "UPI_ATO_SCREENSHARE":
        return build_row(
            "UPI", random.uniform(15000, 70000), "P2P_TRANSFER", random.randint(0, 23),
            velocity=random.randint(2, 5), new_payee=1, new_device=1,
            remote_app=1, drain=True, avg_30d=random.uniform(600, 3000),
            is_fraud=1, tag=chosen
        )
    if chosen == "UPI_MULE_CHAIN":
        return build_row(
            "UPI", random.uniform(8000, 45000), "P2P_TRANSFER", random.randint(0, 23),
            velocity=random.randint(4, 9), new_payee=1, inbound_credit=1,
            avg_30d=random.uniform(600, 2500), is_fraud=1, tag=chosen
        )
    # UPI_REFUND_TRICK
    return build_row(
        "UPI", random.uniform(2000, 20000), "P2P_TRANSFER", random.randint(9, 22),
        velocity=random.randint(1, 3), new_payee=1, inbound_credit=1,
        avg_30d=random.uniform(500, 2000), is_fraud=1, tag="UPI_REFUND_TRICK"
    )


def write_csv(path: Path, rows: list):
    with open(path, mode="w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=FIELDNAMES)
        writer.writeheader()
        writer.writerows(rows)


def main():
    # 1. Main dataset: 5,000 rows (4,650 normal + 150 false-alarm edge + 200 fraud)
    rows = [make_normal_row() for _ in range(4650)]
    rows.extend(make_edge_false_alarm() for _ in range(150))
    rows.extend(make_fraud_row() for _ in range(200))
    random.shuffle(rows)

    for i, row in enumerate(rows, start=1):
        row["txn_id"] = f"TXN{i:06d}"

    write_csv(OUTPUT_DIR / "transactions_synthetic.csv", rows)

    # 2. Small clean sample: 1 row per scenario (for Postman & React demos)
    sample_rows = [make_normal_row()]
    for t in [
        "EDGE_SHARED_IP", "EDGE_REAL_TRAVEL_FEE", "EDGE_FESTIVAL_SPLIT",
        "EDGE_PREPAID_GIFT", "EDGE_COLD_START"
    ]:
        sample_rows.append(make_edge_false_alarm(t))
    for t in [
        "CARD_TESTING", "IMPOSSIBLE_TRAVEL", "COUNTRY_MISMATCH_PREPAID",
        "MIDNIGHT_SPLURGE", "RISKY_MERCHANT", "UPI_NEW_PAYEE_HIGH",
        "UPI_BALANCE_DRAIN", "UPI_QR_SCAM", "UPI_ATO_SCREENSHARE",
        "UPI_MULE_CHAIN", "UPI_REFUND_TRICK"
    ]:
        sample_rows.append(make_fraud_row(t))
    for i, row in enumerate(sample_rows, start=1):
        row["txn_id"] = f"SAMPLE{i:03d}"

    write_csv(OUTPUT_DIR / "sample_test_cases.csv", sample_rows)

    # 3. Broken/boundary rows (to test API validation in Stages 03 and 06)
    invalid_rows = [
        build_row("CARD", 1000, "GROCERY", 12, txn_id="SAMPLE001", tag="INVALID_DUPLICATE_ID"),
        build_row("UPI", -500, "FOOD", 14, txn_id="BAD001", tag="INVALID_NEGATIVE_AMOUNT"),
        build_row("CARD", 0, "GROCERY", 10, txn_id="BAD002", tag="INVALID_ZERO_AMOUNT"),
        build_row("UPI", 1200, "FOOD", 25, txn_id="BAD003", tag="INVALID_HOUR_25"),
        build_row("CARD", 1200, "GROCERY", 10, txn_id="BAD004", sender_id="", tag="INVALID_BLANK_SENDER"),
        build_row("CASH", 500, "GROCERY", 12, txn_id="BAD005", tag="INVALID_CHANNEL"),
        build_row("UPI", 50000.0, "ELECTRONICS", 3, txn_id="BOUND001", new_payee=1, tag="BOUNDARY_EXACT_50K"),
    ]
    write_csv(OUTPUT_DIR / "invalid_edge_cases.csv", invalid_rows)

    fraud_count = sum(1 for r in rows if r["is_fraud"] == 1)
    print(f"Created 3 CSV files inside {OUTPUT_DIR.resolve()}")
    print(f"Main dataset: {len(rows)} rows | Fraud: {fraud_count} ({fraud_count/len(rows)*100:.1f}%)")


if __name__ == "__main__":
    main()
