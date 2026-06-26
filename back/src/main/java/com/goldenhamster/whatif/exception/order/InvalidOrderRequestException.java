package com.goldenhamster.whatif.exception.order;

import com.goldenhamster.whatif.exception.BadRequestException;

public class InvalidOrderRequestException extends BadRequestException {

    public InvalidOrderRequestException(String message) {
        super(message);
    }
}
