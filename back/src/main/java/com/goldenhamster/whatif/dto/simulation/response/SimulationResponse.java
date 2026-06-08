package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import java.math.BigDecimal;

public record SimulationResponse(
        Long simulationId,
        String assetSymbol,
        SimulationStatus status,
        BigDecimal initialAsset
) {

    public static SimulationResponse from(Simulation simulation) {
        return new SimulationResponse(
                simulation.getId(),
                simulation.getAsset().getSymbol(),
                simulation.getStatus(),
                simulation.getInitialAsset()
        );
    }
}
