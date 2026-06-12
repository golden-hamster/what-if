package com.goldenhamster.whatif.exception;

public class OpenPositionNotFoundException extends NotFoundException {

    public OpenPositionNotFoundException() {
        super("정리할 열린 포지션이 없습니다.");
    }
}
