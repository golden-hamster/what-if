package com.goldenhamster.whatif.exception.idempotency;

import com.goldenhamster.whatif.exception.ConflictException;

public class IdempotencyKeyConflictException extends ConflictException {

    public IdempotencyKeyConflictException() {
        super("같은 Idempotency-Key로 다른 요청을 처리할 수 없습니다.");
    }
}

