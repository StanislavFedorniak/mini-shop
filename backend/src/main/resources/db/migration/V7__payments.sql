CREATE TABLE payments (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id            BIGINT       NOT NULL REFERENCES orders (id),
    provider            VARCHAR(20)  NOT NULL,
    provider_session_id VARCHAR(255) NOT NULL,
    checkout_url        TEXT         NOT NULL,
    amount              BIGINT       NOT NULL,
    currency            VARCHAR(3)   NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    expires_at          TIMESTAMPTZ  NOT NULL,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_payments_provider_session UNIQUE (provider, provider_session_id),
    CONSTRAINT ck_payments_provider CHECK (provider IN ('STRIPE')),
    CONSTRAINT ck_payments_status CHECK (status IN ('OPEN', 'PAID', 'FAILED', 'EXPIRED')),
    CONSTRAINT ck_payments_amount CHECK (amount > 0)
);

CREATE INDEX idx_payments_order ON payments (order_id);

CREATE UNIQUE INDEX uq_payments_order_open ON payments (order_id) WHERE status = 'OPEN';
