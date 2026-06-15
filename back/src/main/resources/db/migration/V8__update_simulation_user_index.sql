CREATE INDEX idx_simulations_user_status_created_at
    ON simulations (user_id, status, created_at);

ALTER TABLE simulations DROP INDEX uk_simulations_user_id;
