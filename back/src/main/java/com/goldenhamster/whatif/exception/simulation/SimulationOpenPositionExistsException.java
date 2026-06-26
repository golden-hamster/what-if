package com.goldenhamster.whatif.exception.simulation;

import com.goldenhamster.whatif.exception.ConflictException;

public class SimulationOpenPositionExistsException extends ConflictException {

    private static final String MESSAGE = "열린 포지션이 있어 시뮬레이션을 종료할 수 없습니다.";

    public SimulationOpenPositionExistsException() {
        super(MESSAGE);
    }
}
