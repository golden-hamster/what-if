package com.goldenhamster.whatif.dto.ai;

import com.goldenhamster.whatif.entity.Simulation;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AiReportSimulationContext(
        Long simulationId,
        String assetSymbol,
        LocalDateTime startTime,
        LocalDateTime endTime,
        BigDecimal initialAsset,
        BigDecimal finalAsset,
        BigDecimal profitRate
) {

    public static AiReportSimulationContext from(Simulation simulation) {
        return new AiReportSimulationContext(
                simulation.getId(),
                simulation.getAsset().getSymbol(),
                simulation.getStartTime(),
                simulation.getEndTime(),
                simulation.getInitialAsset(),
                simulation.getFinalAsset(),
                simulation.getProfitRate()
        );
    }
}
