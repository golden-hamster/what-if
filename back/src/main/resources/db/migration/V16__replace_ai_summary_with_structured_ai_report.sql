DELETE FROM outbox_events
WHERE event_type = 'AI_SUMMARY_REQUESTED';

DROP TABLE IF EXISTS ai_summary_citations;
DROP TABLE IF EXISTS ai_summaries;

CREATE TABLE ai_reports (
    id BIGINT NOT NULL AUTO_INCREMENT,
    simulation_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    schema_version INT NULL,
    overall_headline VARCHAR(500) NULL,
    overall_assessment TEXT NULL,
    trading_pattern_analysis TEXT NULL,
    failure_reason TEXT NULL,
    completed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ai_reports_simulation UNIQUE (simulation_id),
    CONSTRAINT fk_ai_reports_simulation
        FOREIGN KEY (simulation_id) REFERENCES simulations (id) ON DELETE CASCADE
);

CREATE TABLE ai_trade_evaluations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ai_report_id BIGINT NOT NULL,
    position_id BIGINT NOT NULL,
    trade_number INT NOT NULL,
    one_line_assessment VARCHAR(500) NOT NULL,
    assessment TEXT NOT NULL,
    reference_basis TEXT NULL,
    market_event_title VARCHAR(500) NULL,
    market_event_context TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ai_trade_evaluations_report_position UNIQUE (ai_report_id, position_id),
    CONSTRAINT uk_ai_trade_evaluations_report_trade_number UNIQUE (ai_report_id, trade_number),
    CONSTRAINT fk_ai_trade_evaluations_report
        FOREIGN KEY (ai_report_id) REFERENCES ai_reports (id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_trade_evaluations_position
        FOREIGN KEY (position_id) REFERENCES positions (id) ON DELETE CASCADE
);

CREATE TABLE ai_report_citations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ai_report_id BIGINT NOT NULL,
    file_id VARCHAR(255) NOT NULL,
    filename VARCHAR(500) NULL,
    title VARCHAR(500) NULL,
    publisher VARCHAR(255) NULL,
    source_url VARCHAR(2048) NULL,
    document_type VARCHAR(50) NULL,
    published_at DATETIME(6) NULL,
    language VARCHAR(20) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ai_report_citations_report_file UNIQUE (ai_report_id, file_id),
    CONSTRAINT fk_ai_report_citations_report
        FOREIGN KEY (ai_report_id) REFERENCES ai_reports (id) ON DELETE CASCADE
);
