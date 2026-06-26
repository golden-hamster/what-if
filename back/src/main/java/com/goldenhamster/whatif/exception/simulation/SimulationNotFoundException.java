package com.goldenhamster.whatif.exception.simulation;

import com.goldenhamster.whatif.exception.NotFoundException;

public class SimulationNotFoundException extends NotFoundException {

    public SimulationNotFoundException() {
        super("진행 중인 시뮬레이션이 없습니다.");
    }

    public SimulationNotFoundException(String message) {
        super(message);
    }
}
