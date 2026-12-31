# Git Workflow & Branching Strategy
**PROJECT 087 | Real-Time Credit Card & UPI Fraud Detection Engine**

---

## 1. Branch Strategy
- **`main`**: Production-ready, protected branch. Only receives tested merges from `develop` or urgent `fix/*` hotfixes via Pull Request.
- **`develop`**: Integration branch for completed features and stages before release to `main`.
- **`feat/<short-topic>`**: Feature branches created from `develop` (e.g., `feat/ml-service-fastapi`, `feat/spring-scoring-api`, `feat/react-review-queue`).
- **`fix/<short-topic>`**: Bug-fix or security-patch branches created from `develop` (or `main` for hotfixes).

## 2. Conventional Commits
Use clear, consistent commit prefixes:
- `feat:` New feature or endpoint (e.g., `feat: add POST /v1/score hybrid scoring endpoint`)
- `fix:` Bug fix or validation correction (e.g., `fix: guard divide-by-zero on cold-start avg_amount_30d`)
- `docs:` Documentation updates (e.g., `docs: update SYSTEM_DESIGN.md for PostgreSQL and Redis`)
- `ci:` CI/CD workflow or Semgrep changes (e.g., `ci: add ruff, pytest, and semgrep checks`)
- `test:` Unit or integration tests (e.g., `test: add FastAPI /predict validation tests`)
- `chore:` Tooling, dependencies, Docker, or formatting updates

## 3. Pull Request (PR) Checklist
Before merging any PR into `develop` or `main`:
1. **Scope & Diff:** Changes stay focused on the target issue/stage; no unrelated edits to `baseline-java/` or `data/raw/`.
2. **Secrets & Privacy:** No `.env`, API keys, JWT secrets, or real PII/financial data committed.
3. **Lint & Tests Pass:**
   - Python (`ml-service/`): `ruff check .` and `pytest` pass cleanly.
   - Java (`backend-spring/`, Stage 05+): `mvn test` passes cleanly.
   - React (`frontend-react/`, Stage 05+): `npm run lint` and `npm run build` pass cleanly.
4. **Security Scan:** Semgrep static scan (`.semgrep.yml`) reports zero blocking findings.
5. **Docs Updated:** Any API, schema, or environment variable changes are reflected in `.env.example` and `docs/SYSTEM_DESIGN.md`.
