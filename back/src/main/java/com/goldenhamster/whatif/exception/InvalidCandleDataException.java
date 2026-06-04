package com.goldenhamster.whatif.exception;

public class InvalidCandleDataException extends BadRequestException {

    public InvalidCandleDataException(String message) {
        super(message);
    }

    public InvalidCandleDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
