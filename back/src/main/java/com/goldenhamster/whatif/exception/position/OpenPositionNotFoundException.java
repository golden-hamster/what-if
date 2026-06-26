package com.goldenhamster.whatif.exception.position;

import com.goldenhamster.whatif.exception.NotFoundException;

public class OpenPositionNotFoundException extends NotFoundException {

    public OpenPositionNotFoundException() {
        super("정리할 열린 포지션이 없습니다.");
    }
}
