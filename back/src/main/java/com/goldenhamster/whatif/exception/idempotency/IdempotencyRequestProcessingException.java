package com.goldenhamster.whatif.exception.idempotency;

import com.goldenhamster.whatif.exception.ConflictException;

public class IdempotencyRequestProcessingException extends ConflictException {

    public IdempotencyRequestProcessingException() {
        super("같은 Idempotency-Key 요청이 처리 중입니다.");
    }
}

