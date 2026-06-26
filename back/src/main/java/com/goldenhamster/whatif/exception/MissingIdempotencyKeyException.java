package com.goldenhamster.whatif.exception;

public class MissingIdempotencyKeyException extends BadRequestException {

    public MissingIdempotencyKeyException() {
        super("Idempotency-Key header가 필요합니다.");
    }
}

