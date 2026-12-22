CREATE TABLE pricing_bucket_configuration (
    bucket VARCHAR(32) PRIMARY KEY,
    mode VARCHAR(20) NOT NULL,
    canary_percentage INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT pricing_bucket_configuration_mode_check
        CHECK (mode IN ('LEGACY_ONLY', 'SHADOW', 'CANARY', 'NEW_ONLY')),
    CONSTRAINT pricing_bucket_configuration_canary_check
        CHECK (canary_percentage BETWEEN 0 AND 100)
);

INSERT INTO pricing_bucket_configuration (bucket, mode, canary_percentage)
VALUES
    ('TOURS', 'LEGACY_ONLY', 0),
    ('EXCURSIONS', 'LEGACY_ONLY', 0),
    ('TICKETS', 'LEGACY_ONLY', 0),
    ('COOKING_CLASSES', 'LEGACY_ONLY', 0);

CREATE TABLE pricing_runtime_settings (
    id SMALLINT PRIMARY KEY,
    kill_switch_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pricing_runtime_settings_singleton_check CHECK (id = 1)
);

INSERT INTO pricing_runtime_settings (id, kill_switch_enabled)
VALUES (1, FALSE);
