package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AiSummaryOutboxFinalizationService {

    private final OutboxEventService outboxEventService;
    private final AiSummaryStateService aiSummaryStateService;

    @Transactional
    public AiSummaryGenerationResult complete(
            Long outboxEventId,
            long fencingToken,
            Long aiSummaryId,
            String summary
    ) {
        return complete(
                outboxEventId,
                fencingToken,
                aiSummaryId,
                AiReportResult.withoutCitations(summary)
        );
    }

    @Transactional
    public AiSummaryGenerationResult complete(
            Long outboxEventId,
            long fencingToken,
            Long aiSummaryId,
            AiReportResult result
    ) {
        if (!outboxEventService.complete(outboxEventId, fencingToken)) {
            return AiSummaryGenerationResult.discarded();
        }

        AiSummaryResponse response = aiSummaryStateService.completeGeneration(
                aiSummaryId,
                result,
                LocalDateTime.now()
        );
        return AiSummaryGenerationResult.applied(response);
    }

    @Transactional
    public AiSummaryGenerationResult completeExisting(
            Long outboxEventId,
            long fencingToken,
            AiSummaryResponse completedResponse
    ) {
        if (!outboxEventService.complete(outboxEventId, fencingToken)) {
            return AiSummaryGenerationResult.discarded();
        }
        return AiSummaryGenerationResult.applied(completedResponse);
    }

    @Transactional
    public AiSummaryGenerationResult failOrRetry(
            Long outboxEventId,
            long fencingToken,
            Long aiSummaryId,
            String failureReason,
            boolean retryable
    ) {
        String normalizedFailureReason = normalizeFailureReason(failureReason);
        OutboxFailureTransition transition = outboxEventService.failOrRetry(
                outboxEventId,
                fencingToken,
                normalizedFailureReason,
                retryable
        );
        if (transition == OutboxFailureTransition.STALE) {
            return AiSummaryGenerationResult.discarded();
        }

        AiSummaryResponse response = transition == OutboxFailureTransition.RETRY_SCHEDULED
                ? aiSummaryStateService.markPendingForRetry(aiSummaryId)
                : aiSummaryStateService.failGeneration(aiSummaryId, normalizedFailureReason);
        return AiSummaryGenerationResult.applied(response);
    }

    private String normalizeFailureReason(String failureReason) {
        if (failureReason == null || failureReason.isBlank()) {
            return "AI 리포트 생성에 실패했습니다.";
        }
        return failureReason;
    }
}
