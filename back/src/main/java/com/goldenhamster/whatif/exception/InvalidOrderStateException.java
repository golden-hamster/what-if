package com.goldenhamster.whatif.exception;

public class InvalidOrderStateException extends ConflictException {

    public InvalidOrderStateException(String message) {
        super(message);
    }
}
