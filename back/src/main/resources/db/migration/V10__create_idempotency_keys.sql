CREATE TABLE idempotency_keys (
                                  id BIGINT NOT NULL AUTO_INCREMENT,
                                  user_id BIGINT NOT NULL,
                                  idempotency_key VARCHAR(255) NOT NULL,
                                  operation VARCHAR(50) NOT NULL,
                                  request_hash VARCHAR(64) NOT NULL,
                                  status VARCHAR(20) NOT NULL,
                                  response_status INT NULL,
                                  response_body TEXT NULL,
                                  created_at DATETIME(6) NOT NULL,
                                  CONSTRAINT pk_idempotency_keys PRIMARY KEY (id),
                                  CONSTRAINT uk_idempotency_keys_user_key UNIQUE (user_id, idempotency_key),
                                  CONSTRAINT fk_idempotency_keys_user_id FOREIGN KEY (user_id) REFERENCES users (id)
);

