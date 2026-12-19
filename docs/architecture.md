# FinSight AI architecture

## Service boundaries

- **Frontend (`frontend/`)**: React, JavaScript, Vite, Tailwind CSS, and accessible UI components. It calls only the Spring Boot API for application data.
- **Backend (`backend/`)**: Java 21 and Spring Boot. It owns authentication, authorization, financial domain rules, persistence, reporting, and the public REST API. PostgreSQL access stays here.
- **AI service (`ai-service/`)**: Python and FastAPI. It handles statement extraction, categorization, anomaly detection, recurring-payment analysis, forecasting, and narrowly scoped AI-assisted explanations. It does not connect directly to PostgreSQL.
- **Database (`database/`)**: PostgreSQL schema baseline and seed data. Schema changes after bootstrap should be managed by backend migrations.

The backend calls the AI service over authenticated service-to-service HTTP. It supplies only the minimum user-authorized context needed for each operation. Financial amounts and dashboard aggregates are computed by backend domain services; an LLM may explain those computed facts but must not invent or calculate authoritative figures.

## Data isolation

Every user-owned row stores `user_id`. Relationships between user-owned entities use composite `(user_id, id)` foreign keys so a row cannot reference another user's entity. API handlers derive the acting user from the authenticated principal; they must never trust a client-supplied user ID for authorization. Built-in categories are provisioned per user and marked as system-managed, so transaction category references remain enforceably user-scoped.

Passwords are stored only as BCrypt hashes. Statement uploads are temporary processing inputs with a clear retention policy; raw files must not be retained indefinitely. Banking credentials, PINs, CVVs, and OTPs are out of scope.

## Implementation phases

1. **Initialization and database** — repository boundaries, PostgreSQL schema and architecture. (Implemented.)
2. **Frontend shell** — responsive layout, navigation, dashboard presentation and explicit sample preview. (Implemented.)
3. **Backend foundation** — Spring Boot API, PostgreSQL migrations, BCrypt authentication, cookie JWT sessions and password reset. (Implemented.)
4. **Core finance** — user-scoped accounts, transactions, budgets, goals and backend-computed dashboard analytics. (Implemented.)
5. **Statement analysis** — in-memory PDF/CSV extraction, editable review, duplicate confirmation and 24-hour temporary extracted data. (Implemented.)
6. **AI foundation** — authenticated FastAPI processing and ML categorization. (Implemented.)
7. **Detection and forecast** — spending anomalies, recurring candidates and estimates with uncertainty. (Implemented.)
8. **Assistant** — authenticated minimal aggregate context, explicit external-processing consent and server-side OpenAI opt-in. (Implemented.)
9. **Operations and preferences** — payment reminders, notifications, CSV/PDF reports and per-user theme preferences. (Implemented.)
10. **Hardening and deployment** — validation, origin checks, service keys, rate limits, test suites, Dockerfiles and Compose runbook. (Implemented; Docker image build requires a running Docker Engine.)
