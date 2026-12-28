ALTER TABLE workflow_execution
    ADD COLUMN result_reference UUID,
    ADD COLUMN lease_until TIMESTAMP WITH TIME ZONE;

ALTER TABLE workflow_execution
    ADD CONSTRAINT ck_workflow_execution_delivery_lease CHECK (
        (status = 'RUNNING' AND lease_until IS NOT NULL)
        OR (status <> 'RUNNING' AND lease_until IS NULL)
    );

ALTER TABLE workflow_outbox
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN available_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN lease_until TIMESTAMP WITH TIME ZONE,
    ADD COLUMN last_error VARCHAR(1024);

UPDATE workflow_outbox
SET status = 'PUBLISHED'
WHERE published_at IS NOT NULL;

ALTER TABLE workflow_outbox
    ADD CONSTRAINT ck_workflow_outbox_status CHECK (
        status IN ('PENDING', 'IN_FLIGHT', 'PUBLISHED', 'DEAD_LETTERED')
    ),
    ADD CONSTRAINT ck_workflow_outbox_attempts CHECK (attempt_count >= 0),
    ADD CONSTRAINT ck_workflow_outbox_lease CHECK (
        (status = 'IN_FLIGHT' AND lease_until IS NOT NULL)
        OR (status <> 'IN_FLIGHT' AND lease_until IS NULL)
    ),
    ADD CONSTRAINT ck_workflow_outbox_delivery CHECK (
        (status = 'PUBLISHED' AND published_at IS NOT NULL)
        OR (status <> 'PUBLISHED' AND published_at IS NULL)
    );

CREATE INDEX idx_workflow_outbox_due
    ON workflow_outbox (available_at, created_at, event_id)
    WHERE status IN ('PENDING', 'IN_FLIGHT');

CREATE TABLE workflow_inbox (
    event_id UUID PRIMARY KEY,
    execution_id UUID NOT NULL REFERENCES workflow_execution (execution_id),
    result_reference UUID NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL
);
