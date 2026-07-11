package com.goldenhamster.whatif.dto.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;

@JsonPropertyOrder({"simulation", "stats", "candleColumns", "positions"})
public record AiReportContext(
        AiReportSimulationContext simulation,
        AiReportStatsContext stats,
        List<AiReportPositionContext> positions
) {

    @JsonProperty("candleColumns")
    public List<String> candleColumns() {
        return AiReportCandleContext.columns();
    }
}
