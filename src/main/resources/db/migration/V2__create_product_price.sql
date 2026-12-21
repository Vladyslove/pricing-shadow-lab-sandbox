CREATE TABLE product_price (
    sku VARCHAR(128) PRIMARY KEY,
    price_amount NUMERIC(19, 4) NOT NULL,
    currency_code VARCHAR(3) NOT NULL,
    version BIGINT NOT NULL CHECK (version >= 0),
    event_id VARCHAR(128) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
