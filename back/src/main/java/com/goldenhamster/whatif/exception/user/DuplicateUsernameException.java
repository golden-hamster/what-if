package com.goldenhamster.whatif.exception.user;

import com.goldenhamster.whatif.exception.ConflictException;

public class DuplicateUsernameException extends ConflictException {

    public DuplicateUsernameException() {
        super("이미 사용 중인 username입니다.");
    }
}
