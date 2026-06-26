package com.goldenhamster.whatif.exception.order;

import com.goldenhamster.whatif.exception.ConflictException;

public class InvalidOrderStateException extends ConflictException {

    public InvalidOrderStateException(String message) {
        super(message);
    }
}
