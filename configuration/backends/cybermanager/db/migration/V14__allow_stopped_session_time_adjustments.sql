ALTER TABLE cybermanager.cm_sessions
    ADD COLUMN debited_minutes INTEGER CHECK (debited_minutes >= 0),
    ADD COLUMN manual_credit_minutes INTEGER CHECK (manual_credit_minutes >= 0);
