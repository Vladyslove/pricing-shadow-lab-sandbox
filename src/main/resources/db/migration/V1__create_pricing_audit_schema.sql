CREATE SEQUENCE revinfo_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE revinfo (
    rev INTEGER PRIMARY KEY DEFAULT nextval('revinfo_seq'),
    revtstmp BIGINT NOT NULL
);

CREATE TABLE price_calculation (
    id UUID PRIMARY KEY,
    order_id VARCHAR(128) NOT NULL,
    bucket VARCHAR(32) NOT NULL,
    source_currency VARCHAR(3) NOT NULL,
    target_currency VARCHAR(3) NOT NULL,
    base_amount NUMERIC(19, 4) NOT NULL,
    discount_amount NUMERIC(19, 4) NOT NULL,
    tax_amount NUMERIC(19, 4) NOT NULL,
    fx_rate NUMERIC(19, 8) NOT NULL,
    final_total NUMERIC(19, 4) NOT NULL,
    tax_mode VARCHAR(20) NOT NULL,
    rounding_mode VARCHAR(24) NOT NULL,
    rounding_contract VARCHAR(16) NOT NULL,
    rule_version VARCHAR(128) NOT NULL,
    calculated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE price_calculation_aud (
    id UUID NOT NULL,
    rev INTEGER NOT NULL REFERENCES revinfo (rev),
    revtype SMALLINT NOT NULL,
    order_id VARCHAR(128),
    bucket VARCHAR(32),
    source_currency VARCHAR(3),
    target_currency VARCHAR(3),
    base_amount NUMERIC(19, 4),
    discount_amount NUMERIC(19, 4),
    tax_amount NUMERIC(19, 4),
    fx_rate NUMERIC(19, 8),
    final_total NUMERIC(19, 4),
    tax_mode VARCHAR(20),
    rounding_mode VARCHAR(24),
    rounding_contract VARCHAR(16),
    rule_version VARCHAR(128),
    calculated_at TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id, rev)
);

CREATE TABLE price_audit_snapshot (
    id UUID PRIMARY KEY,
    calculation_id UUID NOT NULL UNIQUE REFERENCES price_calculation (id),
    order_id VARCHAR(128) NOT NULL,
    rule_version VARCHAR(128) NOT NULL,
    inputs_snapshot TEXT NOT NULL,
    adjustments_snapshot TEXT NOT NULL,
    fx_quote_snapshot TEXT,
    tax_mode VARCHAR(20) NOT NULL,
    rounding_mode VARCHAR(24) NOT NULL,
    rounding_contract VARCHAR(16) NOT NULL,
    final_total NUMERIC(19, 4) NOT NULL,
    currency_code VARCHAR(3) NOT NULL,
    calculated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
