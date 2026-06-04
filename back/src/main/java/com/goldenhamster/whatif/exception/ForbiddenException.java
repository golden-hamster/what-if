package com.goldenhamster.whatif.exception;

public class ForbiddenException extends RuntimeException {

    private static final String MESSAGE = "접근 권한이 없습니다.";

    public ForbiddenException() {
        super(MESSAGE);
    }

    public ForbiddenException(String message) {
        super(message);
    }
}
