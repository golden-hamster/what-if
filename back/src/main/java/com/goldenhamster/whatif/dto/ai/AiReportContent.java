package com.goldenhamster.whatif.dto.ai;

import java.util.List;
import java.util.Objects;

public record AiReportContent(
        String overallHeadline,
        String overallAssessment,
        String tradingPatternAnalysis,
        List<AiTradeEvaluationContent> tradeEvaluations
) {

    public AiReportContent {
        overallHeadline = requireText(overallHeadline, "overallHeadline");
        overallAssessment = requireText(overallAssessment, "overallAssessment");
        tradingPatternAnalysis = requireText(tradingPatternAnalysis, "tradingPatternAnalysis");
        tradeEvaluations = List.copyOf(Objects.requireNonNull(tradeEvaluations));
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        String normalized = value.trim().replaceFirst("\\s+;+$", "").trim();
        if (normalized.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }
}
