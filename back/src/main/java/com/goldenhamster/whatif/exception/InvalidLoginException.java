package com.goldenhamster.whatif.exception;

public class InvalidLoginException extends UnauthorizedException {

    private static final String MESSAGE = "username 또는 password가 올바르지 않습니다.";

    public InvalidLoginException() {
        super(MESSAGE);
    }
}
