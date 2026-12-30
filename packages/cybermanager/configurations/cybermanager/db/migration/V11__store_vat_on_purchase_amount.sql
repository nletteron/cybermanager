-- Leave V10 VAT amounts available as historical data. V11 amounts apply the rate directly to the purchase amount.
ALTER TABLE cybermanager.cm_sale_lines
    ADD COLUMN purchase_vat_amount NUMERIC(38, 2) CHECK (purchase_vat_amount >= 0);

ALTER TABLE cybermanager.cm_sessions
    ADD COLUMN connection_purchase_vat_amount NUMERIC(38, 2) CHECK (connection_purchase_vat_amount >= 0);

CREATE INDEX idx_cm_sessions_ended_at ON cybermanager.cm_sessions (ended_at);
