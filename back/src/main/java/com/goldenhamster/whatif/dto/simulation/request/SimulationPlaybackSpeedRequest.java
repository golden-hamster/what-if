package com.goldenhamster.whatif.dto.simulation.request;

import jakarta.validation.constraints.NotNull;

public record SimulationPlaybackSpeedRequest(
        @NotNull
        Integer speed
) {
}
