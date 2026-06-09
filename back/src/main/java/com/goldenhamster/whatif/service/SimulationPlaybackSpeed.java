package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.exception.InvalidSimulationPlaybackSpeedException;
import java.util.Set;

enum SimulationPlaybackSpeed {

    X1(1),
    X5(5),
    X10(10),
    X30(30);

    static final int DEFAULT_VALUE = 1;
    private static final long BASE_CANDLE_INTERVAL_MILLIS = 60_000L;
    private static final Set<Integer> VALUES = Set.of(X1.value, X5.value, X10.value, X30.value);

    private final int value;

    SimulationPlaybackSpeed(int value) {
        this.value = value;
    }

    static void validate(int speed) {
        if (!VALUES.contains(speed)) {
            throw new InvalidSimulationPlaybackSpeedException();
        }
    }

    static long intervalMillisOf(int speed) {
        validate(speed);
        return BASE_CANDLE_INTERVAL_MILLIS / speed;
    }
}
