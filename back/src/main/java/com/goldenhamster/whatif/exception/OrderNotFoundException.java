package com.goldenhamster.whatif.exception;

public class OrderNotFoundException extends NotFoundException {

    private static final String MESSAGE = "주문을 찾을 수 없습니다.";

    public OrderNotFoundException() {
        super(MESSAGE);
    }
}
