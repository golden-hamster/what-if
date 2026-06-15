package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import java.util.List;
import java.util.Map;

public record SimulationListResponse(
        List<SimulationListItemResponse> simulations
) {

    public static SimulationListResponse of(
            List<Simulation> simulations,
            Map<Long, SimulationStats> statsBySimulationId
    ) {
        List<SimulationListItemResponse> responses = simulations.stream()
                .map(simulation -> SimulationListItemResponse.of(
                        simulation,
                        statsBySimulationId.get(simulation.getId())
                ))
                .toList();

        return new SimulationListResponse(responses);
    }
}
