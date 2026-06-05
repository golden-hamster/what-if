package com.goldenhamster.whatif.exception;

public class SimulationAlreadyExistsException extends ConflictException {

    public SimulationAlreadyExistsException() {
        super("이미 생성된 시뮬레이션이 있습니다.");
    }
}
