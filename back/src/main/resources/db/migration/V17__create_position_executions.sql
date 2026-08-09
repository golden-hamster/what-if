CREATE TABLE position_executions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    position_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    action VARCHAR(20) NOT NULL,
    quantity DECIMAL(19,8) NOT NULL,
    margin DECIMAL(19,8) NOT NULL,
    realized_pnl DECIMAL(19,8) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_position_executions_position_order UNIQUE (position_id, order_id),
    CONSTRAINT fk_position_executions_position
        FOREIGN KEY (position_id) REFERENCES positions (id) ON DELETE CASCADE,
    CONSTRAINT fk_position_executions_order
        FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE
);

CREATE INDEX idx_position_executions_order
    ON position_executions (order_id);
