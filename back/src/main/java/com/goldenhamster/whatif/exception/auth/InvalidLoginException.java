package com.goldenhamster.whatif.exception.auth;

import com.goldenhamster.whatif.exception.UnauthorizedException;

public class InvalidLoginException extends UnauthorizedException {

    private static final String MESSAGE = "username 또는 password가 올바르지 않습니다.";

    public InvalidLoginException() {
        super(MESSAGE);
    }
}
