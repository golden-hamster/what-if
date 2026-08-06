package com.goldenhamster.whatif.dto.ai;

public record AiTradeEvaluationContent(
        int tradeNumber,
        String oneLineAssessment,
        String assessment,
        String referenceBasis,
        String marketEventTitle,
        String marketEventContext
) {

    public AiTradeEvaluationContent {
        if (tradeNumber < 1) {
            throw new IllegalArgumentException("tradeNumber must be positive");
        }
        oneLineAssessment = requireText(oneLineAssessment, "oneLineAssessment");
        assessment = requireText(assessment, "assessment");
        referenceBasis = normalize(referenceBasis);
        marketEventTitle = normalize(marketEventTitle);
        marketEventContext = normalize(marketEventContext);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        String normalized = stripTrailingSeparator(value.trim());
        if (normalized.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = stripTrailingSeparator(value.trim());
        return normalized.codePoints().anyMatch(Character::isLetterOrDigit) ? normalized : null;
    }

    private static String stripTrailingSeparator(String value) {
        return value.replaceFirst("\\s+;+$", "").trim();
    }
}
