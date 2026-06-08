package com.goldenhamster.whatif.exception;

public class SimulationPlaybackSessionNotFoundException extends ConflictException {

    private static final String MESSAGE = "진행 중인 시뮬레이션 스트림이 없습니다.";

    public SimulationPlaybackSessionNotFoundException() {
        super(MESSAGE);
    }
}
