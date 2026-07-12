ALTER TABLE outbox_events
    ADD COLUMN fencing_token BIGINT NOT NULL DEFAULT 0;
