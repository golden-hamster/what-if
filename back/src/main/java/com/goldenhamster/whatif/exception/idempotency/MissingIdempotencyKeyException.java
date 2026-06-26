package com.goldenhamster.whatif.exception.idempotency;

import com.goldenhamster.whatif.exception.BadRequestException;

public class MissingIdempotencyKeyException extends BadRequestException {

    public MissingIdempotencyKeyException() {
        super("Idempotency-Key header가 필요합니다.");
    }
}

