ALTER TABLE cybermanager.cm_connection_pricing_tiers
    ADD COLUMN vat_rate NUMERIC(5, 2) CHECK (vat_rate BETWEEN 0 AND 100);

ALTER TABLE cybermanager.cm_subscription_offers
    ADD COLUMN vat_rate NUMERIC(5, 2) CHECK (vat_rate BETWEEN 0 AND 100);

ALTER TABLE cybermanager.cm_sale_lines
    ADD COLUMN vat_amount NUMERIC(38, 2) CHECK (vat_amount >= 0);

ALTER TABLE cybermanager.cm_sessions
    ADD COLUMN connection_vat_amount NUMERIC(38, 2) CHECK (connection_vat_amount >= 0),
    ADD COLUMN paid_at TIMESTAMP;

CREATE INDEX idx_cm_sessions_paid_at ON cybermanager.cm_sessions (paid_at);
