package com.goldenhamster.whatif.exception;

public class SimulationAlreadyClosedException extends ConflictException {

    private static final String MESSAGE = "이미 종료된 시뮬레이션입니다.";

    public SimulationAlreadyClosedException() {
        super(MESSAGE);
    }
}
