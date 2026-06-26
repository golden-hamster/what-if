package com.goldenhamster.whatif.exception;

public class IdempotencyResponseReadException extends RuntimeException {

    public IdempotencyResponseReadException(Throwable cause) {
        super("멱등성 응답을 읽지 못했습니다.", cause);
    }
}

