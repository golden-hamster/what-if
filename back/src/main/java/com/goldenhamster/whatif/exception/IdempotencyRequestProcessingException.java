package com.goldenhamster.whatif.exception;

public class IdempotencyRequestProcessingException extends ConflictException {

    public IdempotencyRequestProcessingException() {
        super("같은 Idempotency-Key 요청이 처리 중입니다.");
    }
}

