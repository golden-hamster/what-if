package com.goldenhamster.whatif.exception.user;

import com.goldenhamster.whatif.exception.NotFoundException;

public class UserNotFoundException extends NotFoundException {

    public UserNotFoundException() {
        super("사용자를 찾을 수 없습니다.");
    }
}
