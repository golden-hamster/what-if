package com.goldenhamster.whatif.exception.ai;

import com.goldenhamster.whatif.exception.ConflictException;

public class AiSummaryGenerationInProgressException extends ConflictException {

    public AiSummaryGenerationInProgressException() {
        super("AI 리포트 생성이 이미 진행 중입니다.");
    }
}
