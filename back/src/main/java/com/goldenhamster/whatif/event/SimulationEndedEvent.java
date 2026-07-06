package com.goldenhamster.whatif.event;

public record SimulationEndedEvent(
        Long userId,
        Long simulationId
) {
}
