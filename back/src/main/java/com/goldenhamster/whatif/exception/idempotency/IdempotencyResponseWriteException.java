package com.goldenhamster.whatif.exception.idempotency;

public class IdempotencyResponseWriteException extends RuntimeException {

    public IdempotencyResponseWriteException(Throwable cause) {
        super("멱등성 응답을 저장하지 못했습니다.", cause);
    }
}

