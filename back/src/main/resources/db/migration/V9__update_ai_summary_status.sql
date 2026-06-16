ALTER TABLE ai_summaries
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED' COMMENT 'AI 리포트 생성 상태';

ALTER TABLE ai_summaries
    MODIFY COLUMN summary TEXT NULL COMMENT 'AI가 생성한 플레이 리포트';

ALTER TABLE ai_summaries
    ADD COLUMN failure_reason TEXT NULL COMMENT 'AI 리포트 생성 실패 사유';

ALTER TABLE ai_summaries
    ADD COLUMN completed_at DATETIME(6) NULL COMMENT 'AI 리포트 생성 완료 시각';
