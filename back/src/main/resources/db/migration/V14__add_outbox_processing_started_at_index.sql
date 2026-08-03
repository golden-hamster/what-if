CREATE INDEX idx_outbox_events_status_processing_started_at
    ON outbox_events (status, processing_started_at);
