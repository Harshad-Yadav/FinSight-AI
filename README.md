<<<<<<< HEAD
# FinSight AI

FinSight AI is a personal financial intelligence platform. This repository is organized as a modular monorepo: React/Vite is the client, Spring Boot owns financial data and business rules, FastAPI handles document and ML workloads, and PostgreSQL is the system of record.

## Current status

Phases 1–10 are implemented as an end-to-end application foundation: responsive React client, cookie-based account authentication, user-scoped financial APIs, PostgreSQL migrations, statement extraction and duplicate review, budget/goals/reminders/subscriptions, reports, AI-assisted categorization and analysis, containerized deployment, and service tests. The signed-out dashboard remains explicitly labeled sample data; signed-in users see data returned by their own account endpoints.

## Frontend preview

```powershell
cd frontend
npm ci
npm run dev
```

The development server prints its local URL. `npm run build` creates the production bundle in `frontend/dist/`.

## Run the full application

1. Copy `.env.example` to `.env`; set unique `POSTGRES_PASSWORD`, `JWT_SECRET` (base64 encoded secret, at least 32 bytes after decoding), and `AI_SERVICE_KEY` values.
2. Run `docker compose up --build`.
3. Open `http://localhost:8081`, create an account, and add an account/transactions or upload a PDF/CSV statement. Local password-reset emails are visible at `http://localhost:8025` through Mailpit.

PostgreSQL is reachable on port 5432 for local administration. Flyway applies the baseline migration at backend startup. The original statement file is processed in memory and is never retained; extracted rows expire after 24 hours or are cleared after import. External LLM processing is disabled by default and requires both explicit per-request consent and `LLM_ENABLED=true`.

## Run services separately

The React dev server runs at `http://localhost:5173` and proxies `/api` to `http://localhost:8080`. Run the API with `cd backend; .\mvnw.cmd spring-boot:run`. For the AI service, create an isolated Python environment from `ai-service`: `python -m venv .venv; .\.venv\Scripts\Activate.ps1; python -m pip install -r requirements.txt; python -m uvicorn app.main:app --reload --port 8000`. Set `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `JWT_SECRET`, and `AI_SERVICE_KEY` as shown in `.env.example`.

Run checks with `cd frontend; npm test; npm run build`, `cd backend; .\mvnw.cmd test`, and `cd ai-service; python -m pytest` (inside its virtual environment).

PostgreSQL initializes `database/V1__initial_schema.sql` only when the `postgres_data` volume is first created. Back up data before replacing or removing that volume.

## Architecture

See [docs/architecture.md](docs/architecture.md) for service boundaries and data ownership. `database/V1__initial_schema.sql` is the baseline Flyway migration; subsequent changes should use managed migrations rather than editing a live database in place.

## Security baseline

Never commit `.env` or real credentials. The application must not request or store online banking passwords, PINs, CVVs, or OTPs. All financial records are scoped to a user, and child-to-parent relationships include `user_id` in their foreign keys to prevent cross-user references.
=======
# FinSight-AI
FinSight AI is a full-stack personal finance platform for tracking expenses, managing budgets, savings goals, bills, and subscriptions. It features bank statement imports, financial reports, and an AI assistant. Built with React, Spring Boot, FastAPI, PostgreSQL, and Docker.
>>>>>>> 970140b62c3ffd6842e639910851b44475b11c0a
