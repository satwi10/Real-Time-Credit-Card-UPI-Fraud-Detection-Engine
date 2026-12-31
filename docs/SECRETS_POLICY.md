# Secrets & Credential Hygiene Policy
**PROJECT 087 | Real-Time Credit Card & UPI Fraud Detection Engine**

---

## 1. Core Rules
- **No Real Credentials or PII:** Never store or commit real bank account numbers, card numbers, CVVs, PINs, UPI VPAs, or personal data. Only synthetic data (`data/raw/`) is permitted.
- **No Hardcoded Secrets:** Never hardcode passwords, database credentials, Redis passwords, or JWT signing keys in source code, Dockerfiles, or `docker-compose.yml`.
- **Minimum JWT Secret Length:** `JWT_SECRET` must be at least **32 characters** (256+ bits) of high-entropy random data for HS256 signing.

## 2. Local Development (`.env` Only)
- Copy `.env.example` to `.env` locally and replace placeholder values before running services.
- `.env` is ignored by `.gitignore` and must **never** be committed to Git.
- `.env.example` contains only safe placeholder values and documents every required environment variable.

## 3. CI/CD (GitHub Actions Secrets)
- Store CI tokens, registry credentials, and test signing secrets in **GitHub Actions Secrets** (`Settings → Secrets and variables → Actions`).
- Never print secrets in CI logs or workflow `echo` steps.

## 4. Production-Style Docker Runs (`*_FILE` Secret-Mount Pattern)
For production-style container deployments, prefer file-mounted secrets over plain environment variables so secrets do not appear in `docker inspect` output:
- Mount secret files read-only into `/run/secrets/` (e.g., `/run/secrets/postgres_password`, `/run/secrets/redis_password`, `/run/secrets/jwt_secret`).
- Reference them via `*_FILE` environment variables (e.g., `POSTGRES_PASSWORD_FILE=/run/secrets/postgres_password`, `JWT_SECRET_FILE=/run/secrets/jwt_secret`) supported by the official PostgreSQL image and Spring Boot config.

## 5. Secret Rotation Steps
If a secret is ever exposed or due for scheduled rotation:
1. **Generate** a new random secret (e.g., `openssl rand -base64 48` or PowerShell `[Convert]::ToBase64String((1..36 | ForEach-Object { Get-Random -Maximum 256 }))`).
2. **Update** the secret in `.env` (local), GitHub Actions Secrets (CI), or `/run/secrets/*` (containerized environment).
3. **Restart** affected services (`postgres`, `redis`, `backend-spring`) so new connections and JWT signers pick up the updated secret.
4. **Verify** health checks (`GET /health`) and invalidate any active JWT sessions signed with the old key.
5. **Scrub** Git history (`git filter-repo`) immediately if a real secret was accidentally committed.
