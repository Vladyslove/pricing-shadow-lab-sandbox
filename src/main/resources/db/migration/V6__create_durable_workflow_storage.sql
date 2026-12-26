CREATE TABLE workflow_execution (
    execution_id UUID PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    workflow_type VARCHAR(64) NOT NULL,
    schema_version INTEGER NOT NULL,
    payload JSONB NOT NULL,
    payload_fingerprint VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    attempt_count INTEGER NOT NULL,
    max_attempts INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    next_attempt_at TIMESTAMP WITH TIME ZONE,
    last_failure_code VARCHAR(64),
    CONSTRAINT uq_workflow_execution_tenant_idempotency
        UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT ck_workflow_execution_tenant CHECK (btrim(tenant_id) <> ''),
    CONSTRAINT ck_workflow_execution_idempotency CHECK (btrim(idempotency_key) <> ''),
    CONSTRAINT ck_workflow_execution_type CHECK (
        workflow_type ~ '^[A-Z][A-Z0-9_]{0,63}$'
    ),
    CONSTRAINT ck_workflow_execution_version CHECK (schema_version >= 1),
    CONSTRAINT ck_workflow_execution_payload CHECK (jsonb_typeof(payload) = 'object'),
    CONSTRAINT ck_workflow_execution_fingerprint CHECK (
        payload_fingerprint ~ '^[0-9a-f]{64}$'
    ),
    CONSTRAINT ck_workflow_execution_status CHECK (
        status IN ('ACCEPTED', 'RUNNING', 'RETRY_WAIT', 'SUCCEEDED', 'DEAD_LETTERED')
    ),
    CONSTRAINT ck_workflow_execution_attempts CHECK (
        max_attempts BETWEEN 1 AND 100
        AND attempt_count BETWEEN 0 AND max_attempts
    ),
    CONSTRAINT ck_workflow_execution_time CHECK (updated_at >= created_at),
    CONSTRAINT ck_workflow_execution_failure_code CHECK (
        last_failure_code IS NULL
        OR last_failure_code ~ '^[A-Z][A-Z0-9_]{0,63}$'
    ),
    CONSTRAINT ck_workflow_execution_state CHECK (
        (status = 'ACCEPTED' AND attempt_count = 0
            AND next_attempt_at IS NULL AND last_failure_code IS NULL)
        OR (status = 'RUNNING' AND attempt_count > 0 AND next_attempt_at IS NULL)
        OR (status = 'RETRY_WAIT' AND attempt_count > 0
            AND attempt_count < max_attempts
            AND next_attempt_at >= updated_at AND last_failure_code IS NOT NULL)
        OR (status = 'SUCCEEDED' AND attempt_count > 0 AND next_attempt_at IS NULL)
        OR (status = 'DEAD_LETTERED' AND attempt_count = max_attempts
            AND next_attempt_at IS NULL AND last_failure_code IS NOT NULL)
    )
);

CREATE TABLE workflow_outbox (
    event_id UUID PRIMARY KEY,
    execution_id UUID NOT NULL REFERENCES workflow_execution (execution_id),
    event_type VARCHAR(64) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_workflow_outbox_execution_event UNIQUE (execution_id, event_type),
    CONSTRAINT ck_workflow_outbox_payload CHECK (jsonb_typeof(payload) = 'object'),
    CONSTRAINT ck_workflow_outbox_published_time CHECK (
        published_at IS NULL OR published_at >= created_at
    )
);

CREATE INDEX idx_workflow_outbox_pending
    ON workflow_outbox (created_at, event_id)
    WHERE published_at IS NULL;
