package com.goldenhamster.whatif.exception.account;

import com.goldenhamster.whatif.exception.NotFoundException;

public class AccountNotFoundException extends NotFoundException {

    public AccountNotFoundException() {
        super("계좌를 찾을 수 없습니다.");
    }
}
