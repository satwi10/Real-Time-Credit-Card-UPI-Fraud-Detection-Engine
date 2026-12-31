# Stage 02: Research & Analysis (Literature Survey)
**PROJECT 087 | Real-Time Credit Card & UPI Fraud Detection Engine**

*(Note: No performance results are claimed here. All detection metrics, costs, and latency numbers will be measured during evaluation in Stages 03 and 06.)*

---

## 1. Existing Systems Overview
1. **Static Bank / Legacy Rule Engines:** Rely on fixed `if–else` thresholds (e.g., max night-time amount or payments per hour).
   - *Strength:* Very fast, easy to explain, easy to audit.
   - *Weakness:* Rigid cutoffs are easy to dodge, slow to update against new scam tricks, and often trigger high false alarms.
2. **Commercial Payment Gateway Risk Tools:** Modern payment gateways and FinTech platforms (generally exemplified by systems such as Stripe Radar or Razorpay's risk-scoring tools) typically combine rules, device/behavior signals, velocity checks, and machine learning scores inside merchant checkouts.
   - *Strength:* Strong real-world signal coverage and continuous updates.
   - *Weakness:* Proprietary ("black box"), tied to paid merchant accounts, and closed to student customization or open inspection.
3. **Enterprise Real-Time Fraud Platforms:** Large banks typically chain event streams, rules engines, ML models (often gradient-boosted trees), and analyst case-management queues so suspicious alerts go to human investigators instead of blindly failing.

---

## 2. Comparable Project Patterns
| Pattern | How It Works | Limitation |
| :--- | :--- | :--- |
| **Rules-Only System** | Only checks hardcoded `if–else` rules | Misses combined/subtle fraud patterns; high false alarms |
| **Notebook-Only ML Project** | Trains a classifier on a static CSV in Jupyter and prints a score | No API, no database, no duplicate checks, no human review or audit trail |
| **Hybrid Rules + ML + Human Review (Project 087)** | Fast deterministic rules baseline + ML probability score (`pytest`-tested) + Redis velocity cache + PostgreSQL audit log + OpenTelemetry tracing + React review override queue | Needs two runtimes (Java + small Python ML service) and disciplined threshold tuning |

---

## 3. Relevant Literature Themes (Research Summary)
Key research areas relevant to this project:
1. **Imbalanced Classification in Fraud Detection:** Genuine payments heavily outnumber fraudulent ones, so plain *Accuracy* is misleading. Literature consistently recommends **Precision, Recall, and PR-AUC** (plus cost-sensitive evaluation).
2. **Tree-Based Models on Tabular Financial Data:** Ensemble tree models (Random Forest, Gradient Boosting / XGBoost) typically serve as strong practical baselines for structured transaction columns compared to simple linear models, especially when paired with probability calibration.
3. **Hybrid Rules + ML Engines:** Combining transparent business rules (for known threats and compliance cutoffs) with ML scores (for subtle multi-feature patterns) improves adaptability while keeping a dependable fallback if the ML component fails.
4. **Explainability & Human-in-the-Loop Decisions:** Showing plain-English reason codes (and/or feature-importance attributions) helps human reviewers understand alerts, reduces blind trust, and supports auditability.


Dal Pozzolo, A., Boracchi, G., Caelen, O., Alippi, C., & Bontempi, G. (2018). "Credit Card Fraud Detection: A Realistic Modeling and a Novel Learning Strategy." IEEE Transactions on Neural Networks and Learning Systems, pp. 1–14. DOI: 10.1109/tnnls.2017.2736643

Why we cite it: Describes real-world fraud detection layers (rules, data-driven ML model, and human investigators) along with class imbalance, concept drift, and alert-feedback limits.

Chen, T., & Guestrin, C. (2016). "XGBoost: A Scalable Tree Boosting System." Proceedings of KDD '16, August 13–17, 2016, San Francisco, CA, USA, ACM. DOI: 10.1145/2939672.2939785 (also arXiv:1603.02754)

Why we cite it: Introduces XGBoost—the scalable gradient-boosted tree algorithm we plan to use in our Python ML scoring service.

Saito, T., & Rehmsmeier, M. (2015). "The Precision-Recall Plot Is More Informative than the ROC Plot When Evaluating Binary Classifiers on Imbalanced Datasets." PLoS ONE, 10(3): e0118432. DOI: 10.1371/journal.pone.0118432

Why we cite it: Explains why Precision–Recall evaluation (like PR-AUC) gives a much clearer picture than plain Accuracy or ROC on heavily imbalanced datasets where fraud is rare.

Lopez-Rojas, E. A., Elmir, A., & Axelsson, S. (2016). "PaySim: A Financial Mobile Money Simulator for Fraud Detection." The 28th European Modeling and Simulation Symposium, Larnaca, September 26–28, 2016, pp. 249–255.

Why we cite it: Classic reference supporting synthetic mobile-money simulation when real financial logs cannot be shared due to privacy.

Lundberg, S. M., & Lee, S.-I. (2017). "A Unified Approach to Interpreting Model Predictions." NIPS 2017 (arXiv:1705.07874).

Why we cite it: Introduces SHAP additive feature-attribution explanations, supporting our goal of showing human reviewers why a model flagged a transaction.

*(Action item before final report submission: add 3–5 verified citations with exact authors, titles, years, and URLs/DOIs pulled directly from Google Scholar, IEEE Xplore, ACM Digital Library, or arXiv covering imbalanced fraud classification, PaySim/credit-card benchmarks, XGBoost for fraud, and explainable/human-in-the-loop risk review.)*

---

## 4. Public Datasets vs. Our Synthetic Dataset
| Dataset Option | Typical Channel Focus | Pros | Limitations / Why Not Used Alone |
| :--- | :--- | :--- | :--- |
| **Public Credit Card Benchmarks** (e.g., Kaggle Credit Card Fraud Detection) | Credit card transactions | Widely studied imbalanced benchmark for ML comparison | Columns are anonymized PCA numbers (`V1–V28`), so you cannot write realistic business rules or plain-English reason codes; no UPI features |
| **Synthetic Mobile-Money Logs** (e.g., PaySim-style transfer datasets) | Mobile transfers / balance deltas | Closely resembles P2P/UPI balance-drain patterns | Single channel only (no card-testing or country-mismatch signals) |
| **Public E-Commerce Fraud Datasets** (e.g., IEEE-CIS-style benchmarks) | Card-not-present online payments | Rich device and identity signals | Large, complex schema; still lacks UPI-specific workflows |
| **Project 087 Synthetic Generator** (`ml-service/generate_data.py`) | **Unified `CARD` + `UPI`** | Clean readable columns, zero privacy risk, reproducible (`seed = 42`), covers 11 fraud types + 5 false-alarm edge cases + 7 invalid/boundary fixtures | Simplified compared to real bank traffic; must be stated clearly as a limitation (real-world fraud rates are usually lower and noisier) |

*(Action item: if you download any external dataset later for benchmarking, verify its exact current license, row count, and terms on the source page before citing or redistributing it.)*

---

## 5. API Landscape & Integration Boundaries
- **Common Fraud API Patterns in Industry:**
  - Canonical versioned REST/JSON endpoints: `POST /v1/events`, `POST /v1/score`, `GET /v1/alerts`, `POST /v1/feedback`, and `GET /health` returning structured `severity`, `evidence`, `confidence`, `policy`, and `auditId` fields
  - Idempotency keys (`txn_id`) backed by PostgreSQL + Redis to prevent double-scoring retried requests
  - Clear validation error responses (`400 Bad Request` / `409 Conflict` for duplicates) and OpenTelemetry `traceparent`/`request_id` headers for tracing
  - Least-privilege Docker containers and Semgrep SAST checks in CI
- **External Payment APIs (Out of Scope for MVP):**
  - Live banking cores, card-network authorization switches, and regulated UPI/NPCI APIs require formal institutional onboarding, security certifications, and legal compliance. Our MVP simulates those transaction payloads locally with synthetic records—zero live credentials or bank traffic.

---

## 6. Technology Gaps Identified
| Gap in Typical Existing / Student Solutions | How Project 087 Addresses It |
| :--- | :--- |
| Separate handling for cards vs. instant P2P transfers | One unified schema and scoring flow supporting both `CARD` and `UPI` |
| ML models with no measurable baseline to beat | Implements a standalone Java rules baseline (`RulesEngineService`) first for fair comparison |
| "Black-box" fraud flags with no explanation | Returns readable reason codes alongside rule score and ML probability |
| ML-only fragility (crashes block everything) | Safe fallback to Java rules (`RULES_ONLY_FALLBACK`) if the Python ML service is unavailable |
| Missing auditability & override tracking | Persists every input, score, version, latency, and human override in PostgreSQL |

---

## 7. Ethical Risks & Mitigations
- **False-Positive Harm:** Wrongly flagging genuine urgent payments (travel, hospital bills, festival shopping) inconveniences real users. *Mitigation:* Use a middle `FLAG_FOR_REVIEW` tier and track false-positive cost, not just Recall.
- **Cold-Start Bias (Excluding New Users):** New users have no 30-day average spend (`avg_amount_30d = 0`). *Mitigation:* Handle zero safely in rules and avoid automatically labeling cold-start users as risky.
- **Shared-Network / Proxy Bias:** Innocent users on shared mobile carrier IPs (CGNAT) can look like rapid repeat traffic. *Mitigation:* Include `EDGE_SHARED_IP` test cases and avoid blocking on IP velocity alone.
- **Automation Bias:** Human reviewers may blindly trust high ML scores without checking context. *Mitigation:* Show clear reason codes, display uncertainty/probability, and allow explicit manual overrides with notes.
- **Privacy & Over-Collection:** Collecting real card numbers or bank credentials creates severe leak risks. *Mitigation:* Strictly synthetic identifiers, zero real credentials/PII, and no private logs.
- **Synthetic Data Limitations:** Simulated fraud patterns may look cleaner than real-world scams. *Mitigation:* Label all results as synthetic-data evaluations—never claim real-bank readiness.

---

## 8. Feasibility Analysis
- **Technical Feasibility:** High — Core backend, auth, rules, PostgreSQL, Redis, and React fit existing Java/Spring Boot/MERN skills; Python is isolated strictly to a tiny FastAPI/XGBoost ML service with `pytest` and `ruff`.
- **Data Feasibility:** High — Synthetic CSVs are already generated locally with zero licensing or privacy blockers; optional public benchmarks can be added later.
- **Operational & Cost Feasibility:** High — Runs completely on a local Windows 11 laptop using free open-source tools (Java, PostgreSQL 18.7, Redis 8.x, Python, React, Docker, Semgrep, OpenTelemetry) with no paid cloud bills required for MVP.
- **Schedule / Scope Feasibility:** Manageable — Strictly enforcing the MVP boundary (no live bank APIs, no Kubernetes/over-engineering) keeps all 8 Atlas stages achievable.

---

## 9. Baseline Approach & Data Card Summary
- **Baseline Approach:** Deterministic Java rule engine (`baseline-java/RulesEngineService.java`) scoring 8 explicit red-flag rules (`HIGH_NIGHT_AMOUNT`, `HIGH_VELOCITY_1H`, `AMOUNT_SPIKE_VS_AVG`, `UPI_BALANCE_DRAIN`, `CARD_TESTING_PROBE`, `REMOTE_APP_NEW_DEVICE`, `LOCATION_MISMATCH_HIGH`, `RISKY_CATEGORY_NEW_PAYEE`), outputting `0–100` mapped to `APPROVE`, `FLAG_FOR_REVIEW`, or `HOLD_HIGH_RISK`.
- **Source / Data Card & Safety Boundaries:** Full schema, missing-value rules, retention, privacy boundaries, leakage guards, and file listing are documented in **`docs/DATA_DICTIONARY.md`**. Generated assets live in `data/raw/` (`transactions_synthetic.csv`, `sample_test_cases.csv`, and `invalid_edge_cases.csv`) using synthetic identifiers only—zero real credentials, private logs, or live exploitation.
- **Evaluation Status:** Baseline code is ready; formal metrics have **not** been claimed prior to running evaluation.