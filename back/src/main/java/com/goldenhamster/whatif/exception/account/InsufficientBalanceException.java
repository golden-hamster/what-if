package com.goldenhamster.whatif.exception.account;

import com.goldenhamster.whatif.exception.BadRequestException;

public class InsufficientBalanceException extends BadRequestException {

    private static final String MESSAGE = "사용 가능한 잔액이 부족합니다.";

    public InsufficientBalanceException() {
        super(MESSAGE);
    }
}
