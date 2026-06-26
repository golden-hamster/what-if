package com.goldenhamster.whatif.exception.idempotency;

import com.goldenhamster.whatif.exception.BadRequestException;

public class InvalidIdempotencyKeyException extends BadRequestException {

    public InvalidIdempotencyKeyException(String message) {
        super(message);
    }
}

