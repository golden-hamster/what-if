package com.goldenhamster.whatif.exception;

public class SimulationPendingOrderExistsException extends ConflictException {

    private static final String MESSAGE = "대기 중인 지정가 주문이 있어 시뮬레이션을 종료할 수 없습니다.";

    public SimulationPendingOrderExistsException() {
        super(MESSAGE);
    }
}
