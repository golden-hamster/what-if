package com.goldenhamster.whatif.exception.account;

import com.goldenhamster.whatif.exception.BadRequestException;

public class InsufficientLockedBalanceException extends BadRequestException {

    private static final String MESSAGE = "잠긴 잔액이 부족합니다.";

    public InsufficientLockedBalanceException() {
        super(MESSAGE);
    }
}
