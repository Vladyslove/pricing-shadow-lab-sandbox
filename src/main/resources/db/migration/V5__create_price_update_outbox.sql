CREATE TABLE price_update_outbox (
    event_id VARCHAR(128) PRIMARY KEY,
    sku VARCHAR(128) NOT NULL,
    payload BYTEA NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'IN_FLIGHT', 'PUBLISHED', 'DEAD_LETTERED')),
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    available_at TIMESTAMP WITH TIME ZONE NOT NULL,
    lease_until TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    last_error VARCHAR(1024),
    CONSTRAINT ck_price_update_outbox_lease CHECK (
        (status = 'IN_FLIGHT' AND lease_until IS NOT NULL)
        OR (status <> 'IN_FLIGHT' AND lease_until IS NULL)
    ),
    CONSTRAINT ck_price_update_outbox_published CHECK (
        (status = 'PUBLISHED' AND published_at IS NOT NULL)
        OR (status <> 'PUBLISHED' AND published_at IS NULL)
    )
);

CREATE INDEX idx_price_update_outbox_pending
    ON price_update_outbox (available_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_price_update_outbox_expired
    ON price_update_outbox (lease_until, created_at)
    WHERE status = 'IN_FLIGHT';
