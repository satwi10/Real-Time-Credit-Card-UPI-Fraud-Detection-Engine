# Stage 03: System Design Document
**PROJECT 087 | Real-Time Credit Card & UPI Fraud Detection Engine**

*(Tech stack is a project design choice: React UI, Java 21 + Spring Boot 4.2.x backend with springdoc-openapi 3.x, PostgreSQL 18.7 database, Redis 8.x cache, and an isolated Python FastAPI/XGBoost ML microservice with pytest, Ruff, Semgrep SAST, OpenTelemetry tracing, and least-privilege Docker containers.)*

---

## 1. Functional Requirements (What the App Must Do)
- **FR-01 Authentication & Roles:** Users can log in and receive a JWT token tied to one role: `USER`, `REVIEWER`, or `ADMIN`.
- **FR-02 Transaction Submission & Validation:** Authorized users can submit a `CARD` or `UPI` payment for screening. Invalid values (e.g., `amount <= 0`, `hour_of_day` outside `0-23`, blank `sender_id`, unknown `channel`) are rejected with a clear error message.
- **FR-03 Duplicate Protection:** If the same `txn_id` is submitted again, the system rejects it (`409 Conflict`) instead of scoring or storing it twice.
- **FR-04 Hybrid Risk Scoring Pipeline:** Every valid payment is scored by:
  1. The deterministic **Java Rules Baseline** (`0-100` score + rule reason codes).
  2. The isolated **Python ML Service** (`0.0-1.0` probability + top risk reasons).
  If the ML service is unreachable or times out, the system falls back safely to Java rules only (`RULES_ONLY_FALLBACK`).
- **FR-05 Tiered Decisions & Explanations:** Payments map to `APPROVE`, `FLAG_FOR_REVIEW`, or `HOLD_HIGH_RISK`, always returning plain-English reason codes and both rule and ML scores.
- **FR-06 Processing Job Tracking:** Every scoring attempt records a tracked job record (`PENDING` -> `PROCESSING` -> `COMPLETED` / `FALLBACK` / `FAILED`) with timestamps.
- **FR-07 Human Review & Override:** `REVIEWER` and `ADMIN` users can view flagged/held payments, inspect reason codes, and record a manual override (`APPROVE` or `CONFIRM_FRAUD`) with notes.
- **FR-08 History, Reporting & Metrics:** Users can view paginated transaction history with filters; reviewers/admins can view summary metrics (decision counts, channel breakdown, fallback count, override count, latency).
- **FR-09 Admin Configuration & Audit Trail:** `ADMIN` users can update risk thresholds without editing code and view paginated `audit_events` for every key action.
- **FR-10 Health Monitoring (`GET /health`):** Reports API, PostgreSQL, Redis, and ML service reachability.

---

## 2. Non-Functional Requirements (How Well It Must Work)
- **NFR-01 Latency (Target):** Single-transaction scoring response target is under **200 ms (p95)** locally *(to be measured in testing; not claimed yet)*.
- **NFR-02 Availability & Graceful Fallback:** If the Python ML service is down or times out (e.g., > 500 ms), Spring Boot must stay up and return a `RULES_ONLY_FALLBACK` decision rather than crashing.
- **NFR-03 Security:** Passwords stored as salted BCrypt hashes; JWT tokens (`JWT_SECRET` >= 32 chars) protect `/v1/**` and `/api/v1/**`; strict role checks; parameterized JPA/SQL queries; secrets loaded from environment variables or Docker `*_FILE` mounts (never hardcoded); Semgrep SAST scanning in CI; least-privilege non-root Docker containers bound to `127.0.0.1` locally.
- **NFR-04 Traceability & Auditability:** Every request carries a unique `request_id` and OpenTelemetry `traceparent` context. Scoring inputs, model/rules versions, outputs, and manual overrides are written to PostgreSQL audit tables (managed via Flyway).
- **NFR-05 Usability & UI States:** React pages handle **loading**, **empty**, **success**, **validation-error**, and **fallback** states clearly.
- **NFR-06 Maintainability & Modularity:** Python ML logic stays isolated behind one HTTP interface so Java code and ML code can change independently; thresholds live in `system_config`, not hardcoded.
- **NFR-07 Privacy & Data Minimization:** Synthetic/de-identified IDs only; no real card numbers, PINs, or bank credentials collected or logged.
- **NFR-08 Reproducibility:** Fixed random seed (`42`) for synthetic data and versioned rules/model identifiers stored on every prediction.

---

## 3. Use Cases (Who Does What)
| ID | Use Case | Primary Actor | Summary |
| :--- | :--- | :--- | :--- |
| **UC-01** | Login & Access Control | All roles | Actor logs in with email/password and receives a role-scoped JWT token. |
| **UC-02** | Score a Payment | `USER` / `REVIEWER` / `ADMIN` | Submits a `CARD` or `UPI` JSON payload, validates & checks duplicates, runs Rules + ML, saves prediction and audit event, returns decision + reasons. |
| **UC-03** | Handle Duplicate or Bad Input | `USER` | Submitting a repeated `txn_id` returns `409 Conflict`; invalid fields return `400 Bad Request` with field details. |
| **UC-04** | View Transaction History | All roles | Views paginated results filtered by channel, decision, score, or mode (`USER` sees own submissions; `REVIEWER`/`ADMIN` see all). |
| **UC-05** | Review & Override Alert | `REVIEWER` / `ADMIN` | Opens the review queue, inspects reasons/uncertainty, records `APPROVE` or `CONFIRM_FRAUD` with a note. |
| **UC-06** | Tune Thresholds & Inspect Audits | `ADMIN` | Updates decision cutoffs or rule limits in `system_config` and inspects `audit_events` and `/metrics/summary`. |
| **UC-07** | Check Service Health | `ADMIN` / Monitor | Calls `GET /health` to verify backend, PostgreSQL, Redis, and Python ML service status. |

```mermaid
flowchart LR
    U["User / Operator"]
    R["Reviewer / Supervisor"]
    A["Admin"]

    subgraph SYS["PROJECT 087 - Fraud Detection Engine"]
        UC1(["UC-01: Login (JWT)"])
        UC2(["UC-02: Score CARD / UPI Payment"])
        UC3(["UC-03: Reject Invalid / Duplicate Txn"])
        UC4(["UC-04: View Paginated History"])
        UC5(["UC-05: Review & Override Alert"])
        UC6(["UC-06: Tune Thresholds & Audit Log"])
        UC7(["UC-07: Check /health & Metrics"])
    end

    U --> UC1
    U --> UC2
    U --> UC3
    U --> UC4
    R --> UC1
    R --> UC4
    R --> UC5
    R --> UC7
    A --> UC1
    A --> UC5
    A --> UC6
    A --> UC7
```

---

## 4. Application Modules
1. **Frontend Module (`frontend-react/`):** Login screen, Submit Test Payment form, Transaction History table, Review Queue with override modal, Metrics cards, and Admin Config/Audit screens.
2. **API & Security Module (`backend-spring/.../controller`, `security`):** Versioned REST controllers (`/api/v1/**`), `/health`, `RequestIdFilter`, JWT verification, RBAC permissions, and global error handler returning stable error codes.
3. **Validation & Deduplication Module (`dto`, `service/TransactionIntakeService`):** Bean validation (`@Valid`), channel/range rules, cold-start safety checks, and unique `txn_id` verification.
4. **Scoring Worker & Pipeline Module (`service/ScoringWorkerService`, `RulesEngineService`, `MlClientService`):** Manages each `processing_jobs` entry, runs Java deterministic rules, calls Python ML service with a short timeout, combines scores, handles fallback mode, and maps final tiers.
5. **ML Microservice (`ml-service/`):** FastAPI `/predict` endpoint serving the trained XGBoost classifier, probability output, and reason codes; `/health` endpoint; OpenTelemetry-ready `request_id`/`traceparent` logging; `pytest` + `ruff` verified; non-root Docker container.
6. **Storage, Cache & Audit Module (`entity`, `repository`, `service/AuditService`, PostgreSQL 18.7, Redis 8.x):** Persists users, transactions, jobs, predictions, review feedback, audit events, and dynamic config in PostgreSQL (Flyway migrations), paired with Redis for velocity counters and idempotency.
7. **Monitoring & Human Review Module (`ReviewController`, `MetricsController`, `HealthController`):** Exposes operational counters, fallback alerts, latency stats, and reviewer override capture.

```mermaid
classDiagram
    class TransactionController {
        +score(req) ScoreResponse
        +list(filters, page) Page
        +getByTxnId(txnId) TransactionDetail
    }
    class ReviewController {
        +queue(page) Page
        +submitOverride(predictionId, req) ReviewResponse
    }
    class ScoringWorkerService {
        +process(txn, actor) ScoreResponse
        -combineScores(ruleScore, mlProb, cfg) int
        -mapDecision(score, cfg) Decision
    }
    class RulesEngineService {
        +evaluate(txn, limits) RulesResult
    }
    class MlClientService {
        +predict(features, timeoutMs) MlResponse
    }
    class AuditService {
        +record(requestId, actorId, action, entityType, entityId, meta) void
    }
    class Transaction {
        +Long id
        +String txnId
        +String channel
        +BigDecimal amount
        +Integer hourOfDay
    }
    class FraudPrediction {
        +Long id
        +String scoringMode
        +Integer ruleScore
        +BigDecimal mlProbability
        +Integer finalRiskScore
        +String decision
    }
    class ReviewFeedback {
        +Long id
        +String overrideDecision
        +String notes
    }

    TransactionController --> ScoringWorkerService : calls
    ScoringWorkerService --> RulesEngineService : runs baseline
    ScoringWorkerService --> MlClientService : calls /predict
    ScoringWorkerService --> AuditService : logs event
    ReviewController --> AuditService : logs override
    Transaction "1" --> "1" FraudPrediction : produces
    FraudPrediction "1" --> "0..*" ReviewFeedback : reviewed by
```

---

## 5. Recommended End-to-End Architecture Flow
Matches the required pipeline without unnecessary extra infrastructure (e.g., no Kafka/RabbitMQ needed for MVP scale):

**Client / UI** -> **Versioned API** -> **Validation & Authorization** -> **Scoring Worker** -> **Rules + ML Pipeline** -> **Storage (PostgreSQL + Redis)** -> **Monitoring & Human Review**

```mermaid
flowchart LR
    UI["React Client / UI<br/>(User, Reviewer, Admin)"]
    API["Spring Boot 4.2 REST API<br/>(/v1/*, /health)<br/>+ OTel / Request-ID Filter"]
    VAL["Validation, Auth & Dedup<br/>(JWT, RBAC, Bean Validation,<br/>Redis + PG Unique txn_id)"]
    WRK["Scoring Worker Service<br/>(Tracks processing_jobs,<br/>Timeout & Fallback Control)"]
    RULES["Java Rules Engine<br/>(Deterministic Baseline +<br/>Reason Codes)"]
    ML["Python FastAPI ML Service<br/>(XGBoost Probability +<br/>Reason Codes)"]
    DB[("PostgreSQL 18.7 + Redis 8.x<br/>(Transactions, Jobs, Audits,<br/>Velocity & Idempotency)")]
    MON["Monitoring & Human Review<br/>(/v1/alerts, /v1/feedback,<br/>/health, OTel Traces)"]

    UI -->|"HTTPS / JSON + JWT"| API
    API --> VAL
    VAL --> WRK
    WRK --> RULES
    WRK -->|"HTTP POST /predict<br/>(timeout <= 500ms)"| ML
    RULES --> WRK
    ML -.->|"Score or fallback<br/>if unreachable"| WRK
    WRK --> DB
    DB --> MON
    MON -->|"Override / Threshold Update"| UI
```

*(Note: For single real-time transactions, the Scoring Worker runs synchronously inside the request so the caller gets an immediate answer; the same worker design can process batch CSV jobs asynchronously later without changing the API or database model.)*

---

## 6. Data-Flow View (DFD)
```mermaid
flowchart TB
    EXT_U["User / Operator"]
    EXT_R["Reviewer / Supervisor"]
    EXT_A["Admin"]

    P1(("1.0 Validate &<br/>Deduplicate"))
    P2(("2.0 Score<br/>(Rules + ML)"))
    P3(("3.0 Store Result<br/>& Audit Log"))
    P4(("4.0 Human Review<br/>& Feedback"))
    P5(("5.0 Config &<br/>Monitoring"))

    D1[("transactions &<br/>processing_jobs")]
    D2[("fraud_predictions")]
    D3[("review_feedback")]
    D4[("audit_events &<br/>system_config")]

    EXT_U -->|"Raw txn JSON + JWT"| P1
    P1 -->|"Valid txn (no PII)"| D1
    P1 -->|"Sanitized features"| P2
    D4 -->|"Active thresholds"| P2
    P2 -->|"Rule score, ML prob,<br/>decision, reasons"| P3
    P3 --> D2
    P3 --> D4
    P3 -->|"Decision + reason codes"| EXT_U

    D2 -->|"Flagged / Held queue"| P4
    EXT_R -->|"Override + note"| P4
    P4 --> D3
    P4 --> D4

    EXT_A -->|"New thresholds"| P5
    P5 --> D4
    D2 --> P5
    D3 --> P5
    P5 -->|"Metrics & health"| EXT_A
```

---

## 7. Sequence Diagram (Scoring + Fallback + Human Override)
```mermaid
sequenceDiagram
    actor U as User (React)
    participant API as Spring Boot API
    participant W as ScoringWorker
    participant R as RulesEngine (Java)
    participant ML as FastAPI ML Service
    participant DB as PostgreSQL + Redis
    actor Rev as Reviewer (React)

    U->>API: POST /api/v1/transactions/score (JWT, txn JSON)
    API->>API: Attach request_id, verify JWT & role, validate fields
    API->>DB: Check txn_id uniqueness
    alt Duplicate txn_id
        DB-->>API: Already exists
        API-->>U: 409 Conflict (DUPLICATE_TRANSACTION)
    else Valid new transaction
        API->>DB: Insert transaction + job (PROCESSING)
        API->>W: Score transaction
        W->>R: Evaluate 8 rules + dynamic config
        R-->>W: rule_score + rule_reasons
        W->>ML: POST /predict (features, timeout 500ms)
        alt ML service responds OK
            ML-->>W: ml_probability + ml_reasons + model_version
            W->>W: Combine scores -> HYBRID_RULES_ML
        else ML timeout / error
            W->>W: Use rule_score -> RULES_ONLY_FALLBACK
        end
        W->>DB: Save fraud_predictions, update job, insert audit_event
        API-->>U: 201 Created (decision, scores, reasons, request_id)
    end

    opt Flagged or Held transaction
        Rev->>API: GET /api/v1/reviews/queue (JWT REVIEWER)
        API-->>Rev: Flagged payments + reason codes
        Rev->>API: POST /api/v1/reviews/{predictionId} (override + notes)
        API->>DB: Insert review_feedback + audit_event
        API-->>Rev: 201 Created (override saved)
    end
```

---

## 8. Database Schema & ER View
*(Exact PostgreSQL Flyway DDL will live in `backend-spring/src/main/resources/db/migration/V1__init.sql` in Stage 05.)*

```mermaid
erDiagram
    USERS ||--o{ TRANSACTIONS : submits
    USERS ||--o{ REVIEW_FEEDBACK : writes
    USERS ||--o{ AUDIT_EVENTS : triggers
    USERS ||--o{ SYSTEM_CONFIG : updates
    TRANSACTIONS ||--o{ PROCESSING_JOBS : spawns
    TRANSACTIONS ||--|| FRAUD_PREDICTIONS : receives
    PROCESSING_JOBS ||--o| FRAUD_PREDICTIONS : produces
    FRAUD_PREDICTIONS ||--o{ REVIEW_FEEDBACK : reviewed_by

    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash
        enum role
        tinyint is_active
        timestamp created_at
    }
    TRANSACTIONS {
        bigint id PK
        varchar txn_id UK
        enum channel
        varchar sender_id
        varchar receiver_id
        decimal amount
        varchar merchant_category
        tinyint hour_of_day
        bigint submitted_by FK
        timestamp created_at
    }
    PROCESSING_JOBS {
        bigint id PK
        varchar job_uuid UK
        varchar request_id
        bigint transaction_id FK
        enum job_type
        enum status
        timestamp started_at
        timestamp completed_at
    }
    FRAUD_PREDICTIONS {
        bigint id PK
        bigint transaction_id FK "UNIQUE"
        bigint job_id FK
        enum scoring_mode
        varchar rules_version
        varchar model_version
        int rule_score
        decimal ml_probability
        int final_risk_score
        enum decision
        json reason_codes_json
        int latency_ms
        timestamp created_at
    }
    REVIEW_FEEDBACK {
        bigint id PK
        bigint prediction_id FK
        bigint reviewer_id FK
        enum override_decision
        text notes
        timestamp reviewed_at
    }
    AUDIT_EVENTS {
        bigint id PK
        varchar request_id
        bigint actor_id FK
        varchar action
        varchar entity_type
        varchar entity_id
        json metadata_json
        timestamp created_at
    }
    SYSTEM_CONFIG {
        varchar config_key PK
        json config_value_json
        bigint updated_by FK
        timestamp updated_at
    }
```

### Retention & Migration Rules
- **Schema Migrations:** Manage changes via versioned SQL scripts (e.g., Flyway `V1__init.sql` when integrated into Spring Boot).
- **Retention Policy (MVP):** Keep synthetic transactions, predictions, and review feedback for **90 days** in the demo DB (or archive/purge with a scheduled admin cleanup job); retain `audit_events` for **180 days** (append-only, never deleted by standard users).
- **No Unnecessary Storage:** PostgreSQL 18.7 (relational + audit) paired with Redis 8.x (low-latency velocity & idempotency) handles everything cleanly.

---

## 9. Canonical Stage 05 REST API Contract
- **Canonical Stage 05 paths:** `POST /v1/events`, `POST /v1/score`, `GET /v1/alerts`, `POST /v1/feedback`, and `GET /health`
- **Auth header:** `Authorization: Bearer <jwt_token>` on protected `/v1/**` endpoints
- **Tracing headers:** Server generates/echoes `X-Request-Id` and propagates OpenTelemetry `traceparent`
- **Canonical Response Fields:** `severity` (`LOW` | `MEDIUM` | `HIGH`), `evidence` (list of rule/ML reason clues), `confidence` (`0.0`–`1.0`), `policy` (`APPROVE` | `FLAG_FOR_REVIEW` | `HOLD_HIGH_RISK`), and `auditId`
- **Docs:** OpenAPI / Swagger UI auto-generated via `springdoc-openapi` `3.x` at `/swagger-ui.html`

### Endpoint Summary
| Method & Path | Allowed Roles | Purpose | Success Status |
| :--- | :--- | :--- | :--- |
| `GET /health` | Public (basic) | API, PostgreSQL, Redis, and ML service health status | `200 OK` |
| `POST /v1/auth/register` | Public (creates `USER` only) | Register demo user account | `201 Created` |
| `POST /v1/auth/login` | Public | Verify credentials and issue JWT | `200 OK` |
| `POST /v1/events` | `USER`, `REVIEWER`, `ADMIN` | Ingest & deduplicate raw `CARD`/`UPI` event | `201 Created` |
| `POST /v1/score` | `USER`, `REVIEWER`, `ADMIN` | Run Rules + ML hybrid scoring, return `severity`, `evidence`, `confidence`, `policy`, `auditId` | `201 Created` |
| `GET /v1/alerts` | `REVIEWER`, `ADMIN` | Paginated `FLAG_FOR_REVIEW` & `HOLD_HIGH_RISK` alerts queue | `200 OK` |
| `POST /v1/feedback` | `REVIEWER`, `ADMIN` | Save manual override (`APPROVE` / `CONFIRM_FRAUD`) & note tied to `auditId` | `201 Created` |
| `GET /v1/metrics/summary` | `REVIEWER`, `ADMIN` | Decision counts, channel split, fallback/override rate, avg/p95 latency | `200 OK` |
| `GET /v1/admin/config` | `ADMIN` | Read current scoring thresholds | `200 OK` |
| `PUT /v1/admin/config/{key}` | `ADMIN` | Update thresholds (logged in `audit_events`) | `200 OK` |
| `GET /v1/admin/audit-events` | `ADMIN` | Paginated immutable audit log | `200 OK` |

### Sample Request: `POST /api/v1/transactions/score`
```json
{
  "txnId": "SAMPLE012",
  "channel": "UPI",
  "senderId": "USR0042",
  "receiverId": "new_p2p_19@upi",
  "amount": 48000.00,
  "merchantCategory": "P2P_TRANSFER",
  "hourOfDay": 3,
  "txnVelocity1h": 5,
  "smallTxnCount10m": 0,
  "avgAmount30d": 1500.00,
  "isNewPayee": 1,
  "isNewDevice": 1,
  "isRemoteApp": 0,
  "isPrepaidCard": 0,
  "locationMismatch": 0,
  "sharedIpFlag": 0,
  "oldBalance": 50000.00,
  "newBalance": 2000.00,
  "recentInboundCredit": 0
}
```

### Sample Response (`201 Created` - illustrative example, not a measured run)
```json
{
  "requestId": "req-7c2f91d4",
  "txnId": "SAMPLE012",
  "jobStatus": "COMPLETED",
  "scoringMode": "HYBRID_RULES_ML",
  "rulesVersion": "rules-v1.0",
  "modelVersion": "xgb-v1.0",
  "ruleScore": 100,
  "mlProbability": 0.91,
  "finalRiskScore": 95,
  "decision": "HOLD_HIGH_RISK",
  "reasonCodes": [
    "HIGH_NIGHT_AMOUNT",
    "HIGH_VELOCITY_1H",
    "AMOUNT_SPIKE_VS_AVG",
    "UPI_BALANCE_DRAIN"
  ],
  "requiresHumanReview": true,
  "latencyMs": 38
}
```

### Stable Error Format & Codes
```json
{
  "requestId": "req-41a8bc02",
  "errorCode": "DUPLICATE_TRANSACTION",
  "message": "Transaction ID SAMPLE012 was already scored.",
  "timestamp": "2026-12-31T10:55:00Z",
  "details": []
}
```
- `400 VALIDATION_ERROR` - missing/invalid fields (e.g., negative amount, hour `25`, invalid channel)
- `401 UNAUTHORIZED` - missing, invalid, or expired JWT
- `403 FORBIDDEN` - valid JWT, but user's role is not permitted
- `404 NOT_FOUND` - unknown `txnId`, `predictionId`, or `config_key`
- `409 DUPLICATE_TRANSACTION` - `txn_id` already exists
- `500 INTERNAL_ERROR` - unexpected server error (no stack traces leaked to client)

### Internal Contract (Spring Boot -> Python ML Service)
- `POST http://localhost:8000/predict` (kept internal on localhost / private network only, not exposed directly to React clients)
- Sends the numeric/categorical feature payload (excluding IDs like `txnId`, `senderId`, `receiverId`)
- Returns `{ "modelVersion": "xgb-v1.0", "mlProbability": 0.91, "topReasons": [...] }`

---

## 10. Threat Model & Failure Modes (Simple Security View)
| Threat / Failure | Category | Risk | Mitigation |
| :--- | :--- | :--- | :--- |
| **Forged or stolen login token** | Spoofing | High | Signed JWT with short expiry, BCrypt password hashing, secrets stored in env vars (not Git). |
| **Normal user calls Admin/Reviewer API** | Privilege Escalation | High | Method-level RBAC (`@PreAuthorize`); self-registration always assigns `USER` role only. |
| **SQL injection or bad payload** | Tampering | High | Parameterized JPA queries + strict Bean Validation (`@Valid`, numeric bounds, enum checks). |
| **Duplicate replay / double-click attack** | Tampering / Replay | Medium | `UNIQUE` constraint on `transactions.txn_id` + `409 Conflict` handling. |
| **No trace of who changed thresholds or overrode flags** | Repudiation | High | Mandatory `audit_events` row on scoring, overrides, and config updates; no delete API for audits. |
| **Real customer data leaked in logs/DB** | Info Disclosure | High | Synthetic IDs only; never log passwords, JWTs, or raw auth headers; never return stack traces. |
| **Python ML service crashes or hangs** | Availability / DoS | Medium | Short HTTP timeout (500 ms) + automatic fallback to `RULES_ONLY_FALLBACK` + log fallback alert. |
| **API flooded with huge requests** | DoS | Medium | Strict payload size limits, pagination max size (`size <= 100`), optional rate limiting per user/IP. |
| **Reviewer blindly trusts AI score** | Automation Bias | Medium | Show rule score + ML probability + plain-English reason codes; permit manual override with notes. |
| **Maliciously altered CSV / model file** | Model Integrity | Medium | Keep `ml-service/artifacts/` versioned locally, load only trusted local model files, run dependency checks. |

---

## 11. Evaluation Plan (How We Will Prove It Works)
*(Reminder: these are planned checks - report actual measured results only after running Stage 06.)*

### A. Detection & Risk Metrics (Offline Comparison)
Compare **Standalone Java Rules Baseline** vs. **Hybrid Rules + ML** on the exact same held-out imbalanced test split (so neither model sees test rows during training):
- **Precision:** Of payments flagged, how many were actually fraud?
- **Recall:** Of all real frauds in the test set, how many did we catch?
- **PR-AUC:** Overall Precision-Recall balance across thresholds (primary ranking metric for rare fraud).
- **False-Positive Cost:** Count (and illustrative cost) of blocking genuine users - especially false-alarm edge cases (`EDGE_SHARED_IP`, `EDGE_REAL_TRAVEL_FEE`, `EDGE_FESTIVAL_SPLIT`, `EDGE_PREPAID_GIFT`, `EDGE_COLD_START`).
- **Calibration Check:** Compare predicted probabilities against actual fraud rates (e.g., Brier score / reliability check) so a `0.80` score truly reflects higher risk than `0.30`.
- **Fairness / Slice Checks:** Report Recall and false-alarm rates separately for `CARD` vs. `UPI`, `EDGE_COLD_START`, and `EDGE_SHARED_IP`.

### B. Software, Security & Operational Tests
- **Unit Tests:** RulesEngine boundary checks (`amount = 50000`, `avg_amount_30d = 0`, `old_balance = 0`), score tier edges (`34`/`35`, `74`/`75`).
- **Integration Tests:** API -> Worker -> PostgreSQL + Redis persistence, duplicate `txn_id` returns `409`, ML-service-down triggers `RULES_ONLY_FALLBACK`, audit event saved for every action.
- **ML & Security Tests:** `pytest` + `ruff` checks for `ml-service/`, Semgrep SAST scan (`.semgrep.yml`) in CI, least-privilege Docker builds.
- **End-to-End (E2E) Tests:** Login -> Score Payment -> Appears in History & Review Queue -> Reviewer Override -> Metrics Summary updates.
- **Negative & Security Tests:** Invalid inputs from `data/raw/invalid_edge_cases.csv` return `400`, missing JWT returns `401`, `USER` calling `/admin/config` returns `403`, SQL-injection-like strings safely rejected/escaped.
- **Usability / UI State Checks:** Verify React displays loading, empty, success, validation-error, and fallback banner states clearly.
- **Performance Tests:** Send repeated single-scoring requests locally and record **p50, p95, and max latency** plus error rate.
- **Auditability Check:** Verify every test transaction has matching rows in `transactions`, `processing_jobs`, `fraud_predictions`, and `audit_events`.