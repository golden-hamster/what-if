CREATE TABLE outbox_events (
                               id BIGINT NOT NULL AUTO_INCREMENT,
                               event_type VARCHAR(50) NOT NULL,
                               aggregate_type VARCHAR(50) NOT NULL,
                               aggregate_id BIGINT NOT NULL,
                               payload TEXT NOT NULL,
                               status VARCHAR(20) NOT NULL,
                               retry_count INT NOT NULL,
                               next_retry_at DATETIME(6) NOT NULL,
                               processing_started_at DATETIME(6) NULL,
                               processed_at DATETIME(6) NULL,
                               failure_reason TEXT NULL,
                               created_at DATETIME(6) NOT NULL,
                               CONSTRAINT pk_outbox_events PRIMARY KEY (id),
                               CONSTRAINT uk_outbox_events_type_aggregate UNIQUE (
                                   event_type,
                                   aggregate_type,
                                   aggregate_id
                               )
);

CREATE INDEX idx_outbox_events_status_next_retry_at
    ON outbox_events (status, next_retry_at);
