CREATE TABLE ai_summary_citations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ai_summary_id BIGINT NOT NULL,
    file_id VARCHAR(255) NOT NULL,
    filename VARCHAR(500) NULL,
    title VARCHAR(500) NULL,
    publisher VARCHAR(255) NULL,
    source_url VARCHAR(2048) NULL,
    document_type VARCHAR(50) NULL,
    published_at DATETIME(6) NULL,
    language VARCHAR(20) NULL,
    CONSTRAINT pk_ai_summary_citations PRIMARY KEY (id),
    CONSTRAINT fk_ai_summary_citations_ai_summary
        FOREIGN KEY (ai_summary_id) REFERENCES ai_summaries (id) ON DELETE CASCADE,
    CONSTRAINT uk_ai_summary_citations_summary_file UNIQUE (ai_summary_id, file_id)
);
