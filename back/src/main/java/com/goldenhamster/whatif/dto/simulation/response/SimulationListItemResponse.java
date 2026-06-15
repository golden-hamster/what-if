package com.goldenhamster.whatif.dto.simulation.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.SimulationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SimulationListItemResponse(
        Long simulationId,
        String assetSymbol,
        SimulationStatus status,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        LocalDateTime startTime,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        LocalDateTime endTime,
        BigDecimal initialAsset,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        BigDecimal finalAsset,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        BigDecimal profitRate,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        LocalDateTime closedAt,
        SimulationStatsSummaryResponse stats
) {

    public static SimulationListItemResponse of(Simulation simulation, SimulationStats stats) {
        if (simulation.isActive()) {
            return new SimulationListItemResponse(
                    simulation.getId(),
                    simulation.getAsset().getSymbol(),
                    simulation.getStatus(),
                    null,
                    null,
                    simulation.getInitialAsset(),
                    null,
                    null,
                    null,
                    null
            );
        }

        return new SimulationListItemResponse(
                simulation.getId(),
                simulation.getAsset().getSymbol(),
                simulation.getStatus(),
                simulation.getStartTime(),
                simulation.getEndTime(),
                simulation.getInitialAsset(),
                simulation.getFinalAsset(),
                simulation.getProfitRate(),
                simulation.getClosedAt(),
                SimulationStatsSummaryResponse.from(stats)
        );
    }
}
