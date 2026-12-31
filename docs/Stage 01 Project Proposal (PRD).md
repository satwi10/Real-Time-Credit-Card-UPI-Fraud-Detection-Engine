# Stage 01: Project Proposal (PRD)
**PROJECT 087 | Real-Time Credit Card & UPI Fraud Detection Engine**

---

## 1. Project Identification
- **Project ID:** PROJECT 087
- **Title:** Real-Time Credit Card & UPI Fraud Detection Engine
- **Source Status:** Source catalog | **Traceability:** S4 advanced AI portfolio
- **Primary Domain:** D17 – FinTech and Financial Technology
- **Subdomain:** Payment or financial risk analytics
- **Application Area:** Payments, fraud/risk analytics, and financial decision support

---

## 2. Problem Statement
Credit Card and UPI payments finish in seconds, and fraudsters take advantage of that speed—making huge late-night transfers, firing off rapid payments in a row, or tricking users into paying unfamiliar accounts.
- Simple **if–else rules** alone typically have two problems: they can miss clever fraud patterns, or they flag too many normal payments by mistake (false alarms).
- When a payment is flagged, human reviewers often do not get a clear reason *why* it looked risky, and override decisions are not stored in one traceable place—making reviews slow and hard to audit.

---

## 3. Objectives
- **Primary Objective:** Build a production-oriented **Real-Time Credit Card & UPI Fraud Detection Engine** with a clear MVP (minimum viable product) boundary that runs one complete end-to-end screening workflow, keeps an auditable record of every input and output, and shows measurable improvement over a simple rules baseline.
- **Supporting Objectives:**
  1. Combine a simple **rules baseline** with an **ML risk-scoring service** so both Credit Card and UPI payments can be checked consistently.
  2. Show **plain-English reason codes** for every flagged payment so reviewers understand the alert before deciding.
  3. Save every payment, rule hit, ML score, decision, and human override in a database for full traceability.

---

## 4. Target Users
- **Primary End User / Operator:** Submits or simulates Credit Card and UPI payments and views the immediate risk decision.
- **Reviewer / Supervisor:** Checks flagged or high-risk payments, reads the reasons, and submits a manual decision (`APPROVE` or `CONFIRM_FRAUD`) with a short note.
- **Operational Administrator:** Manages user roles, views audit logs, checks system health, and updates rule limits (such as night-time amount caps) without editing code.

---

## 5. Primary End-to-End Workflow
1. **Submit:** A user sends a Credit Card or UPI payment to the backend API.
2. **Validate & Deduplicate:** The system checks required fields and rejects duplicate transaction IDs (`txn_id`).
3. **Score (Rules + ML):** Simple Java rules check fixed red flags, and a small Python ML service returns a risk score (`0.0` to `1.0`) with top contributing reasons.
4. **Decide (3 Clear Tiers):**
   - `0%–34%` risk → **`APPROVE`** (looks normal)
   - `35%–74%` risk → **`FLAG_FOR_REVIEW`** (somewhat unusual; send to reviewer)
   - `75%–100%` risk → **`HOLD_HIGH_RISK`** (very suspicious; hold for human check)
5. **Human Review & Override:** A reviewer inspects flagged or held payments on the dashboard and records the final call with a note.
6. **Audit Log:** The input summary, rule hits, ML score, model version, response time, and any reviewer override are saved in MySQL.

---

## 6. How Suspicious Payments Are Identified
- **Step 1 — Simple Rules (If–Else Checks):** Catch obvious red flags quickly, such as an unusually large amount compared to the user's normal average, high-value spending late at night (12:00 AM – 6:00 AM), too many payments in 1 hour, draining most of the UPI balance, or paying a risky/new merchant. Each hit adds a readable reason code (e.g., `HIGH_NIGHT_AMOUNT`, `HIGH_VELOCITY_1H`).
- **Step 2 — ML Risk Score (0%–100%):** Static cutoffs can be dodged (for example, paying ₹49,000 to avoid a `> ₹50,000` rule). The ML model looks at amount, time, speed, merchant, and balance change *together* using patterns learned from past normal and fraud examples to output a combined risk score.

*(Note: Exact cutoff thresholds like `0.35` / `0.75` will be tuned and checked in Stage 06 based on measured results.)*

---

## 7. Scope & MVP Boundary
### In Scope (First Working Version)
- Login and role-based access (`USER`, `REVIEWER`, `ADMIN`) using JWT.
- Input validation and duplicate `txn_id` handling.
- Hybrid scoring: deterministic Java **rules baseline** + isolated Python **ML scoring service**.
- Tiered decisions (`APPROVE`, `FLAG_FOR_REVIEW`, `HOLD_HIGH_RISK`) with readable reason codes.
- Dashboard with loading, empty, success, validation-error, and fallback states.
- Human review queue with override notes, admin threshold settings, audit logs, and a `/health` check endpoint.

### Out of Scope
- Connecting to live banks, card networks, or real NPCI/UPI gateways.
- Moving, freezing, or blocking real money automatically.
- Storing real customer card numbers, PINs, or bank account credentials.

---

## 8. Planned Tech Stack (Design Choice)
Choosing this stack is a **project design choice** (based on existing skills and keeping the codebase easy to maintain), not a project constraint:
- **Core Backend & Rules Baseline:** Java 21 + Spring Boot 3 (auth, validation, duplicate check, rules engine, REST APIs, audit logging)
- **Database:** MySQL (users, transactions, predictions, reviewer feedback, audit logs, settings)
- **Frontend:** React (dashboard, test payment form, review queue, admin config)
- **ML Scoring Microservice:** Small isolated Python service using FastAPI + `pandas` + `scikit-learn` / XGBoost (returns fraud probability and reason codes)

---

## 9. Assumptions
- Synthetic and/or publicly anonymized payment records are sufficient to test end-to-end workflows, compare the baseline against ML, and simulate edge cases.
- A human reviewer remains responsible for final decisions on medium- and high-risk alerts; this app acts as decision support, not automated banking enforcement.
- Running the services locally with realistic sample traffic is enough to verify functionality, auditability, and scoring latency for the MVP.

---

## 10. Constraints
- **Data Privacy & Safety:** Use fake (synthetic) or publicly de-identified data only—no real personal or banking data.
- **Human-in-the-Loop:** No irreversible financial actions are automated; flagged and held payments require human review and allow override.
- **Explainability & Auditability:** Every decision must record its reason codes, model/rule version, and any manual override.
- **Scope Discipline:** Do not claim target metrics as achieved results; only report numbers measured during testing.

---

## 11. Fraud Activities & Edge Cases to Handle

### A. Credit Card Fraud Activities
- **Card Testing (Tiny Probes):** Several small payments (e.g., ₹10–₹50) back-to-back to check if a stolen card works before a big purchase.
- **Impossible Travel:** Card used in one city/country and shortly after in a faraway location.
- **Country Mismatch & Prepaid Bursts:** Issuing country does not match current login location, or repeated prepaid cards hit the same device/merchant.
- **High-Value Midnight Splurge:** A user who normally spends ₹500–₹2,000 suddenly makes a ₹45,000+ online purchase between 2 AM and 4 AM.
- **Sudden Risky Merchant:** Spending abruptly jumps from groceries/food to high-risk categories (e.g., electronics, crypto, or unfamiliar merchants).

### B. UPI Fraud Activities
- **Large Transfer to a Brand-New Payee:** High-value transfer (e.g., over ₹10,000) to a UPI ID the user has never paid before, especially right after login or at odd hours.
- **Balance-Drain Attack:** One payment wipes out nearly the entire available balance (e.g., 90%+ of `old_balance`).
- **QR Code / Swapped QR Scams:** Victims tricked into scanning a payment QR expecting to receive money, or paying a fake QR pasted over a shop's real code.
- **Account Takeover / SIM Swap & Screen-Sharing:** New `device_id` plus sudden balance drain or rapid transfers shortly after login/reset.
- **Mule Account Chains (Rapid Pass-Through):** Money quickly passes through linked receiver VPAs in minutes.
- **Overpayment / Refund Trick:** Urgent outgoing transfer to a different new VPA right after an incoming credit.

*(Focus note: Because UPI workflows continue to evolve away from older P2P collect requests, this MVP focuses on QR, direct VPA, device, and velocity patterns.)*

### C. "False Alarm" Edge Cases (Genuine Users Who Look Suspicious)
- **Shared Mobile Network IP (Carrier-Grade NAT):** Many real mobile users can share one IP; IP speed alone should not block people.
- **Real Travel or Big Life Expenses:** Legitimate flights, hospital bills, or college fees at midnight should generally route to `FLAG_FOR_REVIEW` instead of permanent rejection.
- **Festival Sales & Splitting Bills:** Several normal UPI payments in 10 minutes during sales or group dinners.
- **Legitimate Prepaid Gift Cards:** Prepaid status alone should not flag fraud without additional risk signals.
- **Brand-New User (Cold Start):** A user with no 30-day average (`avg_amount = 0`) must not cause a divide-by-zero error or get flagged automatically.

### D. Technical & System Edge Cases
- **Duplicate Submission:** Same `txn_id` sent twice (double-click or retry) → reject/ignore duplicate safely instead of scoring twice.
- **Invalid or Missing Fields:** Negative/zero amount, blank `sender_id`, invalid `channel`, or hour outside `0–23` → return `400 Bad Request` with a clear message.
- **Imbalanced Data Trap:** Most payments are genuine, so plain "Accuracy" can be misleading. Evaluate using **Recall, Precision, and PR-AUC** instead.
- **ML Service Down (Fallback Mode):** If the Python ML service crashes or times out, Spring Boot falls back to the **Java Rules Engine**, labels the result `RULES_ONLY_FALLBACK`, and logs the event.
- **Exact Boundary Values:** Test cutoff values directly (e.g., `amount = 50000`, `risk_score = 0.35`, `risk_score = 0.75`) so no transaction slips between tiers.

---

## 12. Three Measurable Success Criteria (Targets to Measure in Stage 06)
1. **Detection Quality vs. Baseline:** The hybrid **Rules + ML** engine achieves higher **PR-AUC** (overall precision–recall balance on rare fraud) and **Recall** (share of real frauds caught) than the standalone **Java rules baseline** on a held-out imbalanced test set, while reporting actual false-positive cost.
2. **Scoring Latency:** Single-transaction scoring API response time stays under **200 ms (p95)** in the local test environment.
3. **Auditability & Traceability:** **100%** of test transactions, rule hits, ML scores, model versions, decision tiers, and manual reviewer overrides are successfully recorded in MySQL audit tables (verified via integration tests).