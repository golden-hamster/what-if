package com.goldenhamster.whatif.exception.candle;

import com.goldenhamster.whatif.exception.BadRequestException;

public class InvalidCandleDataException extends BadRequestException {

    public InvalidCandleDataException(String message) {
        super(message);
    }

    public InvalidCandleDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
