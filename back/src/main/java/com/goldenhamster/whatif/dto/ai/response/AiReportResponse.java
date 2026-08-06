package com.goldenhamster.whatif.dto.ai.response;

import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.AiReportStatus;
import java.time.LocalDateTime;
import java.util.List;

public record AiReportResponse(
        Long simulationId,
        AiReportStatus status,
        Integer schemaVersion,
        String overallHeadline,
        String overallAssessment,
        String tradingPatternAnalysis,
        List<AiTradeEvaluationResponse> tradeEvaluations,
        String failureReason,
        LocalDateTime completedAt,
        LocalDateTime createdAt,
        List<AiReportCitationResponse> citations
) {

    public static AiReportResponse from(AiReport aiReport) {
        return new AiReportResponse(
                aiReport.getSimulation().getId(),
                aiReport.getStatus(),
                aiReport.getSchemaVersion(),
                aiReport.getOverallHeadline(),
                aiReport.getOverallAssessment(),
                aiReport.getTradingPatternAnalysis(),
                aiReport.getTradeEvaluations().stream()
                        .map(AiTradeEvaluationResponse::from)
                        .toList(),
                aiReport.getFailureReason(),
                aiReport.getCompletedAt(),
                aiReport.getCreatedAt(),
                aiReport.getCitations().stream()
                        .map(AiReportCitationResponse::from)
                        .toList()
        );
    }
}
