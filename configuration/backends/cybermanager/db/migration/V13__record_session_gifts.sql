ALTER TABLE cybermanager.cm_sessions
    ADD COLUMN gifted BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX uq_cm_customer_debts_current_sale
    ON cybermanager.cm_customer_debts (sale_id)
    WHERE sale_id IS NOT NULL AND status IN ('OPEN', 'GIFT');

DROP INDEX cybermanager.uq_cm_customer_debts_open_sale;
