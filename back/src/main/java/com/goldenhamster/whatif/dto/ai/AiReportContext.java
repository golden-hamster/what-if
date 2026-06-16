package com.goldenhamster.whatif.dto.ai;

import java.util.List;

public record AiReportContext(
        AiReportSimulationContext simulation,
        AiReportStatsContext stats,
        List<AiReportPositionContext> positions
) {
}
