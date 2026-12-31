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
- **Primary Objective:** Build a production-oriented **Real-Time Credit Card & UPI Fraud Detection Engine** with a clear MVP boundary that runs one complete end-to-end screening workflow, keeps an auditable record of every input and output, and shows measurable improvement over a simple rules baseline.
- **Supporting Objectives:**
  1. Combine a simple **rules baseline** with an **ML risk-scoring service** so both Credit Card and UPI payments can be checked consistently.
  2. Show **plain-English reason codes and evidence** for every flagged payment so reviewers understand the alert before deciding.
  3. Save every payment, rule hit, ML score, decision, and human override in **PostgreSQL** for full traceability.

---

## 4. Target Users
- **Primary End User / Operator:** Submits or simulates Credit Card and UPI payments and views the immediate risk decision.
- **Reviewer / Supervisor:** Checks flagged or high-risk payments, reads the evidence, and submits a manual decision (`APPROVE` or `CONFIRM_FRAUD`) with a short note.
- **Operational Administrator:** Manages user roles, views audit logs, checks system health, and updates rule limits (such as night-time amount caps) without editing code.

---

## 5. Primary End-to-End Workflow & Canonical Stage 05 API Contract
1. **Ingest Event (`POST /v1/events`):** A user or upstream simulator submits a Credit Card or UPI payment event; the backend validates fields and rejects duplicate `txn_id`s (`409 Conflict`).
2. **Score (`POST /v1/score`):** Simple Java rules check fixed red flags, Redis supports low-latency velocity/idempotency state, and the isolated Python ML service returns a risk probability (`0.0` to `1.0`) with top contributing reasons.
3. **Decide & Return Structured Response:** Responses include **`severity`**, **`evidence`**, **`confidence`**, **`policy`**, and **`auditId`** across 3 decision tiers:
   - `0%–34%` risk → **`APPROVE`** (severity `LOW`)
   - `35%–74%` risk → **`FLAG_FOR_REVIEW`** (severity `MEDIUM`)
   - `75%–100%` risk → **`HOLD_HIGH_RISK`** (severity `HIGH`)
4. **Alerts Queue (`GET /v1/alerts`):** Reviewers inspect flagged or held payments on the dashboard.
5. **Human Review & Override (`POST /v1/feedback`):** A reviewer records the final call (`APPROVE` or `CONFIRM_FRAUD`) with a note, linked to the `auditId`.
6. **Health (`GET /health`):** Reports backend, PostgreSQL, Redis, and ML service reachability.
7. **Audit Log:** Every input summary, rule hit, ML score, model version, OpenTelemetry `traceparent`/`request_id`, response time, and reviewer override is saved in **PostgreSQL** (managed via Flyway migrations).

---

## 6. Planned Tech Stack (Design Choice)
- **Core Backend & Rules Baseline:** Java 21 + Spring Boot 3 (auth, validation, duplicate check, rules engine, REST APIs, Flyway migrations, audit logging)
- **Primary Database:** **PostgreSQL 18.7** (users, transactions, predictions, reviewer feedback, audit logs, dynamic policy/config)
- **Cache & Velocity Store:** **Redis 8.x** (low-latency velocity counters, idempotency, rate-limiting)
- **Frontend:** React (dashboard, test payment form, review queue, admin config)
- **ML Scoring Microservice:** Isolated Python FastAPI + `pandas` + `scikit-learn` + `xgboost` service, tested with **`pytest`** and linted with **`ruff`**
- **Observability, Security & Deployment:** **OpenTelemetry** tracing (`traceparent` / `request_id`), **Semgrep** SAST scanning in CI, and **least-privilege Docker** containers (non-root users, `127.0.0.1` local bindings)

---

## 7. Scope & MVP Boundary
### In Scope
- Login and role-based access (`USER`, `REVIEWER`, `ADMIN`) using JWT.
- Canonical Stage 05 endpoints: `POST /v1/events`, `POST /v1/score`, `GET /v1/alerts`, `POST /v1/feedback`, and `GET /health` returning `severity`, `evidence`, `confidence`, `policy`, and `auditId`.
- Hybrid scoring: deterministic Java rules baseline + isolated Python ML scoring service with `RULES_ONLY_FALLBACK`.
- Dashboard with loading, empty, success, validation-error, and fallback states.

### Out of Scope
- Connecting to live banks, card networks, or real NPCI/UPI gateways.
- Moving, freezing, or blocking real money automatically.
- Storing real customer card numbers, PINs, or bank account credentials.

---

## 8. Measurable Success Criteria (Targets to Measure in Stage 06)
1. **Detection Quality vs. Baseline:** Hybrid **Rules + ML** achieves higher **PR-AUC** and **Recall** than the standalone Java rules baseline on the held-out imbalanced test set while keeping false positives low.
2. **Scoring Latency:** Single-transaction scoring API response time stays under **200 ms (p95)** locally.
3. **Auditability & Traceability:** **100%** of test transactions, rule hits, ML scores, model versions, decisions, and manual overrides are recorded in **PostgreSQL** audit tables.
