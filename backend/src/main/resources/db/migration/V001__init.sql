-- =================================================================
-- FinTech Personal Cabinet — Initial schema
-- PostgreSQL 15+
-- =================================================================

CREATE SCHEMA IF NOT EXISTS fintech;
SET search_path TO fintech, public;

-- Enable extensions
CREATE EXTENSION IF NOT EXISTS "pgcrypto";   -- for gen_random_uuid(), crypto functions
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ----------------------------------------------------------------
-- users
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(255) UNIQUE NOT NULL,
    phone           VARCHAR(20)  UNIQUE NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    first_name      VARCHAR(100) NOT NULL,
    last_name       VARCHAR(100) NOT NULL,
    middle_name     VARCHAR(100),
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    is_verified     BOOLEAN NOT NULL DEFAULT FALSE,
    two_factor_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_login_at   TIMESTAMPTZ
);

CREATE INDEX idx_users_email  ON users (email);
CREATE INDEX idx_users_phone  ON users (phone);

-- ----------------------------------------------------------------
-- refresh_tokens (JWT rotation)
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS refresh_tokens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash      VARCHAR(255) NOT NULL,
    user_agent      VARCHAR(500),
    ip_address      VARCHAR(45),
    expires_at      TIMESTAMPTZ NOT NULL,
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user   ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_hash   ON refresh_tokens (token_hash);

-- ----------------------------------------------------------------
-- otp_codes (2FA)
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS otp_codes (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash       VARCHAR(255) NOT NULL,
    purpose         VARCHAR(50) NOT NULL,   -- 'login', 'transaction', 'reset'
    attempts        INT NOT NULL DEFAULT 0,
    max_attempts    INT NOT NULL DEFAULT 3,
    expires_at      TIMESTAMPTZ NOT NULL,
    used_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_otp_user  ON otp_codes (user_id);

-- ----------------------------------------------------------------
-- accounts
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS accounts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    type            VARCHAR(20)  NOT NULL,    -- 'debit', 'credit', 'savings'
    currency        CHAR(3) NOT NULL DEFAULT 'RUB',
    balance         NUMERIC(18,2) NOT NULL DEFAULT 0,
    status          VARCHAR(20) NOT NULL DEFAULT 'active',  -- 'active', 'frozen', 'closed'
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version         INT NOT NULL DEFAULT 1    -- optimistic locking
);

CREATE INDEX idx_accounts_user      ON accounts (user_id);
CREATE INDEX idx_accounts_status    ON accounts (status);

-- ----------------------------------------------------------------
-- categories (для аналитики расходов)
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS categories (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(50) UNIQUE NOT NULL,
    icon            VARCHAR(50),
    color           VARCHAR(7),
    is_system       BOOLEAN NOT NULL DEFAULT FALSE
);

INSERT INTO categories (name, icon, color, is_system) VALUES
    ('Продукты',       'shopping_cart', '#4CAF50', TRUE),
    ('Транспорт',      'directions_bus','#2196F3', TRUE),
    ('Кафе и рестораны','restaurant',   '#FF9800', TRUE),
    ('Жильё',          'home',          '#9C27B0', TRUE),
    ('Здоровье',       'local_hospital','#F44336', TRUE),
    ('Развлечения',    'movie',         '#E91E63', TRUE),
    ('Одежда',         'checkroom',     '#00BCD4', TRUE),
    ('Связь',          'phone',         '#607D8B', TRUE),
    ('Переводы',       'swap_horiz',    '#795548', TRUE),
    ('Прочее',         'category',      '#9E9E9E', TRUE)
ON CONFLICT (name) DO NOTHING;

-- ----------------------------------------------------------------
-- transactions
-- Партицирование по дате (month) для масштабируемости.
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS transactions (
    id              UUID NOT NULL DEFAULT gen_random_uuid(),
    from_account_id UUID REFERENCES accounts(id) ON DELETE CASCADE,
    to_account_id   UUID REFERENCES accounts(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type            VARCHAR(20) NOT NULL,    -- 'transfer', 'p2p', 'deposit', 'withdrawal'
    amount          NUMERIC(18,2) NOT NULL,
    currency        CHAR(3) NOT NULL DEFAULT 'RUB',
    description     VARCHAR(500),
    category_id     UUID REFERENCES categories(id),
    counterparty_phone VARCHAR(20),
    status          VARCHAR(20) NOT NULL DEFAULT 'completed',  -- 'pending', 'completed', 'failed'
    idempotency_key VARCHAR(100),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id, created_at)
) PARTITION BY RANGE (created_at);

-- Партиции по месяцам (пример для 2025 года)
CREATE TABLE IF NOT EXISTS transactions_2025_01 PARTITION OF transactions
    FOR VALUES FROM ('2025-01-01') TO ('2025-02-01');
CREATE TABLE IF NOT EXISTS transactions_2025_02 PARTITION OF transactions
    FOR VALUES FROM ('2025-02-01') TO ('2025-03-01');
CREATE TABLE IF NOT EXISTS transactions_2025_03 PARTITION OF transactions
    FOR VALUES FROM ('2025-03-01') TO ('2025-04-01');
CREATE TABLE IF NOT EXISTS transactions_2025_04 PARTITION OF transactions
    FOR VALUES FROM ('2025-04-01') TO ('2025-05-01');
CREATE TABLE IF NOT EXISTS transactions_2025_05 PARTITION OF transactions
    FOR VALUES FROM ('2025-05-01') TO ('2025-06-01');
CREATE TABLE IF NOT EXISTS transactions_2025_06 PARTITION OF transactions
    FOR VALUES FROM ('2025-06-01') TO ('2025-07-01');
CREATE TABLE IF NOT EXISTS transactions_2025_07 PARTITION OF transactions
    FOR VALUES FROM ('2025-07-01') TO ('2025-08-01');
CREATE TABLE IF NOT EXISTS transactions_2025_08 PARTITION OF transactions
    FOR VALUES FROM ('2025-08-01') TO ('2025-09-01');
CREATE TABLE IF NOT EXISTS transactions_2025_09 PARTITION OF transactions
    FOR VALUES FROM ('2025-09-01') TO ('2025-10-01');
CREATE TABLE IF NOT EXISTS transactions_2025_10 PARTITION OF transactions
    FOR VALUES FROM ('2025-10-01') TO ('2025-11-01');
CREATE TABLE IF NOT EXISTS transactions_2025_11 PARTITION OF transactions
    FOR VALUES FROM ('2025-11-01') TO ('2025-12-01');
CREATE TABLE IF NOT EXISTS transactions_2025_12 PARTITION OF transactions
    FOR VALUES FROM ('2025-12-01') TO ('2026-01-01');
CREATE TABLE IF NOT EXISTS transactions_default PARTITION OF transactions DEFAULT;

CREATE INDEX idx_transactions_user_date    ON transactions (user_id, created_at DESC);
CREATE INDEX idx_transactions_account      ON transactions (from_account_id);
CREATE INDEX idx_transactions_category     ON transactions (category_id);
-- Идемпотентность: UNIQUE (user_id, idempotency_key).
-- На родительской partitioned-таблице UNIQUE обязан включать ключ
-- партиционирования (created_at), поэтому создаём уникальный индекс
-- на каждой партиции — защита от повторного списания при replay.
DO $$
DECLARE part TEXT;
BEGIN
    FOR part IN
        SELECT tablename FROM pg_tables
        WHERE schemaname = 'fintech' AND tablename LIKE 'transactions\_%'
    LOOP
        EXECUTE format(
            'CREATE UNIQUE INDEX IF NOT EXISTS %I ON fintech.%I (user_id, idempotency_key) WHERE idempotency_key IS NOT NULL',
            'uq_' || part || '_idem', part
        );
    END LOOP;
END $$;
-- GIN-индекс для поиска по описанию
CREATE INDEX idx_transactions_description  ON transactions USING GIN (to_tsvector('russian', description))
    WHERE description IS NOT NULL;

-- ----------------------------------------------------------------
-- audit_log (append-only — для соответствия ФЗ-152 и ФЗ-115)
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS audit_log (
    id              BIGSERIAL PRIMARY KEY,
    user_id         UUID,
    action          VARCHAR(100) NOT NULL,
    entity_type     VARCHAR(50),
    entity_id       UUID,
    ip_address      VARCHAR(45),
    user_agent      VARCHAR(500),
    metadata        JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_user      ON audit_log (user_id);
CREATE INDEX idx_audit_action    ON audit_log (action);
CREATE INDEX idx_audit_created   ON audit_log (created_at DESC);

-- ----------------------------------------------------------------
-- notifications
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    channel         VARCHAR(20) NOT NULL,    -- 'push', 'sms', 'email'
    title           VARCHAR(200),
    body            TEXT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'pending',  -- 'pending', 'sent', 'failed', 'delivered'
    attempts        INT NOT NULL DEFAULT 0,
    sent_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_user_status ON notifications (user_id, status);

-- ----------------------------------------------------------------
-- Triggers: updated_at
-- ----------------------------------------------------------------
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_users_updated    ON users;
CREATE TRIGGER trg_users_updated    BEFORE UPDATE ON users    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

DROP TRIGGER IF EXISTS trg_accounts_updated ON accounts;
CREATE TRIGGER trg_accounts_updated BEFORE UPDATE ON accounts FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------
-- Demo data (тестовый пользователь)
-- ----------------------------------------------------------------
-- Пароль: Test12345! (bcrypt hash для dev-окружения)
INSERT INTO users (email, phone, password_hash, first_name, last_name, is_verified)
VALUES (
    'demo@fintech.local',
    '+79991234567',
    '$2a$12$eXpcaBx9MmX5DA6LUvarveqEAnln4Hp2EARkn5E319DmRS.57w7rK',
    'Demo',
    'User',
    TRUE
) ON CONFLICT (email) DO NOTHING;

-- Демо-счета
INSERT INTO accounts (user_id, name, type, balance)
SELECT id, 'Основной счёт', 'debit', 125000.00 FROM users WHERE email='demo@fintech.local'
ON CONFLICT DO NOTHING;

INSERT INTO accounts (user_id, name, type, balance)
SELECT id, 'Накопительный', 'savings', 540000.00 FROM users WHERE email='demo@fintech.local'
ON CONFLICT DO NOTHING;

-- ----------------------------------------------------------------
GRANT USAGE ON SCHEMA fintech TO PUBLIC;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA fintech TO PUBLIC;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA fintech TO PUBLIC;
