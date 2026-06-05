package com.goldenhamster.whatif.exception;

public class AccountNotFoundException extends NotFoundException {

    public AccountNotFoundException() {
        super("계좌를 찾을 수 없습니다.");
    }
}
