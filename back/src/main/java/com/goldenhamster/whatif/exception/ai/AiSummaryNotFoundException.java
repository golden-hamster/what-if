package com.goldenhamster.whatif.exception.ai;

import com.goldenhamster.whatif.exception.NotFoundException;

public class AiSummaryNotFoundException extends NotFoundException {

    public AiSummaryNotFoundException() {
        super("AI 리포트를 찾을 수 없습니다.");
    }
}
