package com.goldenhamster.whatif.exception.candle;

import com.goldenhamster.whatif.exception.NotFoundException;

public class CandleDataNotFoundException extends NotFoundException {

    public CandleDataNotFoundException(String message) {
        super(message);
    }
}
