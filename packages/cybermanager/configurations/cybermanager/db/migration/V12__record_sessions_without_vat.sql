ALTER TABLE cybermanager.cm_sessions
    ADD COLUMN vat_exempt BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE cybermanager.cm_sales
    ADD COLUMN vat_exempt_session_id UUID;
