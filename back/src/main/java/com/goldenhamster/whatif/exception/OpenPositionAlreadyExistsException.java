package com.goldenhamster.whatif.exception;

public class OpenPositionAlreadyExistsException extends ConflictException {

    private static final String MESSAGE = "이미 열린 포지션이 있습니다.";

    public OpenPositionAlreadyExistsException() {
        super(MESSAGE);
    }
}
