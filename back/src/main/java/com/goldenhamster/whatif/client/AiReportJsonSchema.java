package com.goldenhamster.whatif.client;

import java.util.List;
import java.util.Map;

final class AiReportJsonSchema {

    private AiReportJsonSchema() {
    }

    static Map<String, Object> schema() {
        Map<String, Object> nullableString = Map.of("type", List.of("string", "null"));
        Map<String, Object> tradeEvaluation = Map.of(
                "type", "object",
                "additionalProperties", false,
                "properties", Map.of(
                        "tradeNumber", Map.of("type", "integer", "minimum", 1),
                        "oneLineAssessment", Map.of("type", "string"),
                        "assessment", Map.of("type", "string"),
                        "referenceBasis", nullableString,
                        "marketEventTitle", nullableString,
                        "marketEventContext", nullableString
                ),
                "required", List.of(
                        "tradeNumber",
                        "oneLineAssessment",
                        "assessment",
                        "referenceBasis",
                        "marketEventTitle",
                        "marketEventContext"
                )
        );
        return Map.of(
                "type", "object",
                "additionalProperties", false,
                "properties", Map.of(
                        "overallHeadline", Map.of("type", "string"),
                        "overallAssessment", Map.of("type", "string"),
                        "tradingPatternAnalysis", Map.of("type", "string"),
                        "tradeEvaluations", Map.of("type", "array", "items", tradeEvaluation)
                ),
                "required", List.of(
                        "overallHeadline",
                        "overallAssessment",
                        "tradingPatternAnalysis",
                        "tradeEvaluations"
                )
        );
    }
}
