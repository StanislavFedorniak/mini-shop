CREATE TABLE processed_webhook_events (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider    VARCHAR(20)  NOT NULL,
    event_id    VARCHAR(255) NOT NULL,
    event_type  VARCHAR(255) NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_processed_webhook_events_provider_event UNIQUE (provider, event_id),
    CONSTRAINT ck_processed_webhook_events_provider CHECK (provider IN ('STRIPE'))
);
