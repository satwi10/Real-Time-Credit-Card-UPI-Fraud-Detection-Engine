# Stage 02: Data Dictionary & Evidence Plan
**PROJECT 087 | Real-Time Credit Card & UPI Fraud Detection Engine**

## 1. Data Source, License & Collection Date
- **Primary Source (MVP):** Synthetic (fake) dataset generated reproducibly by `ml-service/generate_data.py` using a fixed random seed (`seed = 42`).
- **License / Permissions:** Self-generated project asset (no third-party private data, no special bank permission required).
- **Generation Date:** December 31, 2026 (transaction timestamps span December 2026).
- **Optional Future Benchmark:** Public anonymized payment datasets (such as public credit card or mobile-money fraud datasets) may be checked later for comparison; verify each dataset's license before downloading or publishing.

## 2. Privacy Boundaries & Safety Rules
- **No Real Financial or Personal Data:** Zero real card numbers, CVVs, PINs, bank account numbers, phone numbers, names, or real UPI IDs are used.
- **Fake Identifiers Only:** Users and receivers use placeholder IDs (`USR0001`, `MRC_GROCERY_01`, `newpayee_12@upi`).
- **Human Review:** Flags generated from this data are for decision support only—never for automatic real-money actions.
- **Retention & Access:** Local CSV files stay inside `data/raw/` (add large generated files to `.gitignore` if needed). Only project developers and local services access them; no external cloud sharing of raw records unless intentionally published as sample data.

## 3. Dataset Files Created
| File | Approx. Size | Purpose |
| :--- | :--- | :--- |
| `data/raw/transactions_synthetic.csv` | 5,000 rows (~4% fraud) | Main dataset for rules baseline testing and ML training/evaluation |
| `data/raw/sample_test_cases.csv` | 17 rows | 1 clean example of each normal, fraud, and false-alarm scenario (great for Postman/React demos) |
| `data/raw/invalid_edge_cases.csv` | 7 rows | Broken/edge inputs (duplicate ID, negative amount, invalid hour, etc.) to test API validation |

*(Note: Real-world payment fraud rates are usually lower than 4%. A ~4% synthetic rate keeps the dataset imbalanced enough to test Recall/Precision/PR-AUC while still giving the ML model enough fraud examples to learn from.)*

## 4. Schema (Columns & Units)
| Column Name | Type | Allowed Values / Unit | Description | Used for ML? |
| :--- | :--- | :--- | :--- | :--- |
| `txn_id` | String | Unique, e.g., `TXN000001` | Transaction ID for duplicate detection | No (ID only) |
| `timestamp` | ISO Datetime | `YYYY-MM-DDTHH:MM:SS` | When the payment happened | No (audit only) |
| `channel` | Category | `CARD`, `UPI` | Payment channel | Yes |
| `sender_id` | String | e.g., `USR0042` | Fake sender account ID | No (ID only) |
| `receiver_id` | String | e.g., `shop_01@upi` | Fake merchant or UPI payee | No (ID only) |
| `amount` | Decimal | INR (`> 0`) | Payment amount | Yes |
| `merchant_category` | Category | `GROCERY`, `FOOD`, `UTILITY`, `TRAVEL`, `HOSPITAL`, `EDUCATION`, `ELECTRONICS`, `P2P_TRANSFER`, `CRYPTO`, `GIFT_CARD`, `UNKNOWN_QR` | Spending category | Yes |
| `hour_of_day` | Integer | `0`–`23` | Hour of transaction (24-hour clock) | Yes |
| `is_night` | Integer | `0` or `1` | `1` if `hour_of_day` is between `0` and `5` | Yes |
| `txn_velocity_1h` | Integer | `>= 0` | Payments from this sender in the last 1 hour | Yes |
| `small_txn_count_10m` | Integer | `>= 0` | Tiny ₹10–₹50 payments in the last 10 min (card-testing check) | Yes |
| `avg_amount_30d` | Decimal | INR (`>= 0`) | User's 30-day average spend (`0` = brand-new user / cold start) | Yes |
| `is_new_payee` | Integer | `0` or `1` | `1` if first time paying this receiver/VPA | Yes |
| `is_new_device` | Integer | `0` or `1` | `1` if payment came from an unfamiliar device | Yes |
| `is_remote_app` | Integer | `0` or `1` | `1` if screen-sharing app flag is simulated | Yes |
| `is_prepaid_card` | Integer | `0` or `1` | `1` for prepaid card (`0` for UPI) | Yes |
| `location_mismatch` | Integer | `0` or `1` | `1` for country mismatch or impossible travel | Yes |
| `shared_ip_flag` | Integer | `0` or `1` | `1` if user is on a shared mobile network IP (false-alarm test) | Yes |
| `old_balance` | Decimal | INR (`>= 0`) or empty | Balance before payment (empty for `CARD`) | Yes (UPI) |
| `new_balance` | Decimal | INR (`>= 0`) or empty | Balance after payment (empty for `CARD`) | Yes (UPI) |
| `recent_inbound_credit` | Integer | `0` or `1` | `1` if user just received money (refund trick / mule chain signal) | Yes |
| `is_fraud` | Integer | `0` (genuine) or `1` (fraud) | Ground-truth label | Target label |
| `scenario_tag` | String | e.g., `CARD_TESTING`, `NORMAL` | Explains *which* scenario generated the row | **No** (test/audit only—prevents cheating) |

## 5. Missing-Value & Data Quality Rules
- **`old_balance` / `new_balance`:** Intentionally **empty** for `CARD` rows (card networks do not share your bank balance with merchants). For `UPI` rows, `old_balance` must be `>= amount` so `new_balance >= 0`.
- **Cold-Start Rule (`avg_amount_30d == 0`):** Brand-new users have no past average. Never compute `amount / avg_amount_30d` directly—check for `0` first to avoid divide-by-zero crashes.
- **Validation Rejections (API enforces later):** Missing `sender_id`, `amount <= 0`, `hour_of_day` outside `0–23`, unknown `channel`, or duplicate `txn_id` must be rejected with a clear error message.
- **Leakage Guard:** Never pass `txn_id`, `timestamp`, `sender_id`, `receiver_id`, `is_fraud`, or `scenario_tag` as input features when training the ML model.