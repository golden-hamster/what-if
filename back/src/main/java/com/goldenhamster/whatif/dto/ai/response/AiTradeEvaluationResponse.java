package com.goldenhamster.whatif.dto.ai.response;

import com.goldenhamster.whatif.entity.AiTradeEvaluation;

public record AiTradeEvaluationResponse(
        Long positionId,
        Integer tradeNumber,
        String oneLineAssessment,
        String assessment,
        String referenceBasis,
        String marketEventTitle,
        String marketEventContext
) {

    public static AiTradeEvaluationResponse from(AiTradeEvaluation evaluation) {
        return new AiTradeEvaluationResponse(
                evaluation.getPosition().getId(),
                evaluation.getTradeNumber(),
                evaluation.getOneLineAssessment(),
                evaluation.getAssessment(),
                evaluation.getReferenceBasis(),
                evaluation.getMarketEventTitle(),
                evaluation.getMarketEventContext()
        );
    }
}
