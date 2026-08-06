package com.goldenhamster.whatif.dto.ai;

import java.time.LocalDateTime;

public record AiReportRetrievalContext(
        String assetSymbol,
        LocalDateTime startTime,
        LocalDateTime endTime
) {

    public static AiReportRetrievalContext from(AiReportSimulationContext simulation) {
        return new AiReportRetrievalContext(
                simulation.assetSymbol(),
                simulation.startTime(),
                simulation.endTime()
        );
    }
}
