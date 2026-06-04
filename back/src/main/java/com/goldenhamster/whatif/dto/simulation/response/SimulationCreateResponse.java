package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import java.math.BigDecimal;

public record SimulationCreateResponse(
        Long simulationId,
        String assetSymbol,
        int speed,
        SimulationStatus status,
        BigDecimal initialAsset
) {

    public static SimulationCreateResponse from(Simulation simulation) {
        return new SimulationCreateResponse(
                simulation.getId(),
                simulation.getAsset().getSymbol(),
                simulation.getSpeed(),
                simulation.getStatus(),
                simulation.getInitialAsset()
        );
    }
}
