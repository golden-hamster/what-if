package com.goldenhamster.whatif.exception;

public class InvalidIdempotencyKeyException extends BadRequestException {

    public InvalidIdempotencyKeyException(String message) {
        super(message);
    }
}

