-- FinSight AI initial PostgreSQL schema.
-- IDs are UUIDs. Child rows carry user_id and use composite foreign keys so
-- records cannot reference accounts/categories owned by another user.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(320) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    bank_name VARCHAR(120),
    account_type VARCHAR(24) NOT NULL CHECK (account_type IN ('SAVINGS', 'CURRENT', 'CREDIT_CARD', 'CASH', 'OTHER')),
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    opening_balance NUMERIC(19,4) NOT NULL DEFAULT 0,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_accounts_user_id UNIQUE (user_id, id)
);

CREATE TABLE IF NOT EXISTS categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(80) NOT NULL,
    kind VARCHAR(12) NOT NULL CHECK (kind IN ('INCOME', 'EXPENSE', 'BOTH')),
    is_system BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_categories_user_id UNIQUE (user_id, id)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_categories_user_name
    ON categories (user_id, lower(name));

CREATE TABLE IF NOT EXISTS uploaded_statements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    account_id UUID,
    original_filename VARCHAR(255) NOT NULL,
    file_type VARCHAR(12) NOT NULL CHECK (file_type IN ('PDF', 'CSV')),
    content_sha256 CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PROCESSING', 'REVIEW', 'COMPLETED', 'FAILED')),
    failure_reason TEXT,
    extracted_data JSONB NOT NULL DEFAULT '[]'::jsonb,
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ,
    retention_expires_at TIMESTAMPTZ,
    CONSTRAINT uq_statements_user_id UNIQUE (user_id, id),
    CONSTRAINT fk_statements_account_owner FOREIGN KEY (user_id, account_id) REFERENCES accounts(user_id, id) ON DELETE SET NULL (account_id)
);
CREATE INDEX IF NOT EXISTS ix_statements_user_uploaded ON uploaded_statements(user_id, uploaded_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS uq_statements_user_content_active
    ON uploaded_statements(user_id, content_sha256) WHERE status IN ('PROCESSING', 'REVIEW', 'COMPLETED');

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_password_reset_user_expiry ON password_reset_tokens(user_id, expires_at DESC);

CREATE TABLE IF NOT EXISTS transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    account_id UUID,
    category_id UUID,
    statement_id UUID,
    transaction_date DATE NOT NULL,
    description VARCHAR(500) NOT NULL,
    merchant VARCHAR(200),
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    direction VARCHAR(8) NOT NULL CHECK (direction IN ('INCOME', 'EXPENSE')),
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    payment_method VARCHAR(40),
    reference VARCHAR(160),
    fingerprint CHAR(64) NOT NULL,
    duplicate_of UUID,
    duplicate_status VARCHAR(12) NOT NULL DEFAULT 'CLEAR' CHECK (duplicate_status IN ('CLEAR', 'REVIEW', 'CONFIRMED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_transactions_user_id UNIQUE (user_id, id),
    CONSTRAINT fk_transactions_account_owner FOREIGN KEY (user_id, account_id) REFERENCES accounts(user_id, id) ON DELETE SET NULL (account_id),
    CONSTRAINT fk_transactions_category_owner FOREIGN KEY (user_id, category_id) REFERENCES categories(user_id, id) ON DELETE SET NULL (category_id),
    CONSTRAINT fk_transactions_statement_owner FOREIGN KEY (user_id, statement_id) REFERENCES uploaded_statements(user_id, id) ON DELETE SET NULL (statement_id),
    CONSTRAINT fk_transactions_duplicate_owner FOREIGN KEY (user_id, duplicate_of) REFERENCES transactions(user_id, id) ON DELETE SET NULL (duplicate_of)
);
CREATE INDEX IF NOT EXISTS ix_transactions_user_date ON transactions(user_id, transaction_date DESC);
CREATE INDEX IF NOT EXISTS ix_transactions_user_category_date ON transactions(user_id, category_id, transaction_date DESC);
CREATE INDEX IF NOT EXISTS ix_transactions_user_account_date ON transactions(user_id, account_id, transaction_date DESC);
CREATE INDEX IF NOT EXISTS ix_transactions_user_fingerprint ON transactions(user_id, fingerprint);

CREATE TABLE IF NOT EXISTS budgets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category_id UUID NOT NULL,
    name VARCHAR(120) NOT NULL,
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    alert_thresholds SMALLINT[] NOT NULL DEFAULT ARRAY[75, 90, 100]::SMALLINT[],
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_budgets_period CHECK (period_end >= period_start),
    CONSTRAINT ck_budgets_thresholds CHECK (array_position(alert_thresholds, NULL) IS NULL AND 0 < ALL(alert_thresholds) AND 100 >= ALL(alert_thresholds)),
    CONSTRAINT uq_budgets_user_id UNIQUE (user_id, id),
    CONSTRAINT fk_budgets_category_owner FOREIGN KEY (user_id, category_id) REFERENCES categories(user_id, id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS ix_budgets_user_period ON budgets(user_id, period_start, period_end);

CREATE TABLE IF NOT EXISTS subscriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    transaction_id UUID,
    name VARCHAR(160) NOT NULL,
    merchant VARCHAR(200),
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    frequency VARCHAR(12) NOT NULL CHECK (frequency IN ('WEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY', 'OTHER')),
    next_renewal DATE,
    status VARCHAR(12) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'PAUSED', 'CANCELLED')),
    detection_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_subscriptions_user_id UNIQUE (user_id, id),
    CONSTRAINT fk_subscriptions_transaction_owner FOREIGN KEY (user_id, transaction_id) REFERENCES transactions(user_id, id) ON DELETE SET NULL (transaction_id)
);
CREATE INDEX IF NOT EXISTS ix_subscriptions_user_status_renewal ON subscriptions(user_id, status, next_renewal);

CREATE TABLE IF NOT EXISTS savings_goals (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    target_amount NUMERIC(19,4) NOT NULL CHECK (target_amount > 0),
    current_amount NUMERIC(19,4) NOT NULL DEFAULT 0 CHECK (current_amount >= 0),
    target_date DATE,
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_savings_goals_user_id UNIQUE (user_id, id)
);

CREATE TABLE IF NOT EXISTS reminders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subscription_id UUID,
    name VARCHAR(160) NOT NULL,
    amount NUMERIC(19,4) CHECK (amount IS NULL OR amount >= 0),
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    due_date DATE NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reminders_user_id UNIQUE (user_id, id),
    CONSTRAINT fk_reminders_subscription_owner FOREIGN KEY (user_id, subscription_id) REFERENCES subscriptions(user_id, id) ON DELETE SET NULL (subscription_id)
);
CREATE INDEX IF NOT EXISTS ix_reminders_user_due ON reminders(user_id, due_date, status);

CREATE TABLE IF NOT EXISTS notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind VARCHAR(32) NOT NULL,
    title VARCHAR(180) NOT NULL,
    body TEXT NOT NULL,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_notifications_user_id UNIQUE (user_id, id)
);
CREATE INDEX IF NOT EXISTS ix_notifications_user_unread ON notifications(user_id, created_at DESC) WHERE read_at IS NULL;

CREATE TABLE IF NOT EXISTS ai_insights (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    insight_type VARCHAR(40) NOT NULL,
    title VARCHAR(180) NOT NULL,
    explanation TEXT NOT NULL,
    severity VARCHAR(12) NOT NULL CHECK (severity IN ('INFO', 'LOW', 'MEDIUM', 'HIGH')),
    related_category_id UUID,
    recommended_action TEXT,
    calculation_context JSONB NOT NULL DEFAULT '{}'::jsonb,
    generated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    dismissed_at TIMESTAMPTZ,
    CONSTRAINT uq_ai_insights_user_id UNIQUE (user_id, id),
    CONSTRAINT fk_ai_insights_category_owner FOREIGN KEY (user_id, related_category_id) REFERENCES categories(user_id, id) ON DELETE SET NULL (related_category_id)
);
CREATE INDEX IF NOT EXISTS ix_ai_insights_user_generated ON ai_insights(user_id, generated_at DESC);

CREATE TABLE IF NOT EXISTS user_preferences (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    theme VARCHAR(8) NOT NULL DEFAULT 'LIGHT' CHECK (theme IN ('LIGHT', 'DARK', 'SYSTEM')),
    locale VARCHAR(16) NOT NULL DEFAULT 'en-IN',
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
