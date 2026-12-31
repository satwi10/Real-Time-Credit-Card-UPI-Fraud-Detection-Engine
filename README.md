# PROJECT 087: Real-Time Credit Card & UPI Fraud Detection Engine

A hybrid **Rules + XGBoost ML** fraud detection engine for Credit Card (`CARD`) and UPI (`UPI`) payments, built with Java 21 / Spring Boot (Stage 05), PostgreSQL 18.7, Redis 8.x, an isolated Python FastAPI + XGBoost ML microservice, and a React dashboard (Stage 05).

## Repository Layout
- `baseline-java/` — Standalone Java rules baseline & evaluator (`BaselineRunner`)
- `data/raw/` — Synthetic datasets (`transactions_synthetic.csv`, `sample_test_cases.csv`, `invalid_edge_cases.csv`)
- `ml-service/` — Isolated FastAPI + XGBoost scoring service, training/comparison script, Dockerfile, and `pytest` suite
- `backend-spring/` — Spring Boot backend (Stage 05; Dockerfile placeholder ready)
- `frontend-react/` — React frontend (Stage 05; Dockerfile placeholder ready)
- `docs/` — PRD, Research & Analysis, System Design, Data Dictionary, Git Workflow, Secrets Policy, and benchmark results

---

## Local Development Setup (Windows PowerShell / CMD)

### 1. Create Local Environment File
**PowerShell:**
```powershell
Copy-Item .env.example .env
```
**CMD:**
```cmd
copy .env.example .env
```
Edit `.env` to set strong local passwords and a random `JWT_SECRET` (at least 32 characters). Never commit `.env`.

### 2. Start Full Stack or Infrastructure (Docker Compose)
**Infrastructure only (PostgreSQL 18.7 & Redis 8.x):**
```powershell
docker compose up -d postgres redis
docker compose ps
```
**Full containerized stack (`postgres`, `redis`, `ml-service`, `backend-spring`, `frontend-react`):**
```powershell
docker compose --profile app up --build
```
- Frontend UI: `http://127.0.0.1:3000`
- Backend API & Swagger UI: `http://127.0.0.1:8080/swagger-ui.html` (canonical endpoints: `/health`, `/v1/auth/login`, `/v1/auth/register`, `/v1/events`, `/v1/score`, `/v1/alerts`, `/v1/feedback`, `/v1/transactions`, `/v1/metrics/summary`, `/v1/admin/config/{key}`, `/v1/admin/audit-events`)

### 3. Run the Python ML Service (`ml-service/`)
**PowerShell:**
```powershell
ml-service\.venv\Scripts\Activate.ps1
cd ml-service
ruff check .
pytest
uvicorn app:app --host 127.0.0.1 --port 8000
```
**CMD:**
```cmd
ml-service\.venv\Scripts\activate.bat
cd ml-service
ruff check .
pytest
uvicorn app:app --host 127.0.0.1 --port 8000
```
Verify health at `http://127.0.0.1:8000/health`.

### 4. Run the Java Rules Baseline (Optional Verification)
```powershell
javac baseline-java\TransactionRecord.java baseline-java\RulesEngineService.java baseline-java\BaselineRunner.java
java -cp baseline-java BaselineRunner
```
