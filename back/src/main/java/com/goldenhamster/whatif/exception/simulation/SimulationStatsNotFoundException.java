package com.goldenhamster.whatif.exception.simulation;

import com.goldenhamster.whatif.exception.NotFoundException;

public class SimulationStatsNotFoundException extends NotFoundException {

    public SimulationStatsNotFoundException() {
        super("시뮬레이션 통계를 찾을 수 없습니다.");
    }
}
