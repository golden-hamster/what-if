package com.goldenhamster.whatif.exception;

public class ConflictException extends RuntimeException {

    private static final String MESSAGE = "리소스 상태가 충돌했습니다.";

    public ConflictException() {
        super(MESSAGE);
    }

    public ConflictException(String message) {
        super(message);
    }
}
