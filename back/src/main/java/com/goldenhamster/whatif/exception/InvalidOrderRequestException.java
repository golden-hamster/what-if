package com.goldenhamster.whatif.exception;

public class InvalidOrderRequestException extends BadRequestException {

    public InvalidOrderRequestException(String message) {
        super(message);
    }
}
