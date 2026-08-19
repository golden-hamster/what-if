package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.dto.ai.AiReportRequestStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SimulationFinishResponse(
        Long simulationId,
        String assetSymbol,
        SimulationStatus status,
        LocalDateTime startTime,
        LocalDateTime endTime,
        BigDecimal initialAsset,
        BigDecimal finalAsset,
        BigDecimal profitRate,
        LocalDateTime closedAt,
        AiReportRequestStatus aiReportRequestStatus
) {

    public static SimulationFinishResponse of(
            Simulation simulation,
            AiReportRequestStatus aiReportRequestStatus
    ) {
        return new SimulationFinishResponse(
                simulation.getId(),
                simulation.getAsset().getSymbol(),
                simulation.getStatus(),
                simulation.getStartTime(),
                simulation.getEndTime(),
                simulation.getInitialAsset(),
                simulation.getFinalAsset(),
                simulation.getProfitRate(),
                simulation.getClosedAt(),
                aiReportRequestStatus
        );
    }
}
