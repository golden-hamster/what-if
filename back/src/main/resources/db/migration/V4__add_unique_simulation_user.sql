ALTER TABLE simulations
    ADD CONSTRAINT uk_simulations_user_id UNIQUE (user_id);
