package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiReportResponse;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AiReportOutboxFinalizationService {

    private final OutboxEventService outboxEventService;
    private final AiReportStateService aiReportStateService;

    @Transactional
    public AiReportGenerationResult complete(
            Long outboxEventId,
            long fencingToken,
            Long aiReportId,
            AiReportResult result
    ) {
        if (!outboxEventService.complete(outboxEventId, fencingToken)) {
            return AiReportGenerationResult.discarded();
        }

        AiReportResponse response = aiReportStateService.completeGeneration(
                aiReportId,
                result,
                LocalDateTime.now()
        );
        return AiReportGenerationResult.applied(response);
    }

    @Transactional
    public AiReportGenerationResult completeExisting(
            Long outboxEventId,
            long fencingToken,
            AiReportResponse completedResponse
    ) {
        if (!outboxEventService.complete(outboxEventId, fencingToken)) {
            return AiReportGenerationResult.discarded();
        }
        return AiReportGenerationResult.applied(completedResponse);
    }

    @Transactional
    public AiReportGenerationResult failOrRetry(
            Long outboxEventId,
            long fencingToken,
            Long aiReportId,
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
            return AiReportGenerationResult.discarded();
        }

        AiReportResponse response = transition == OutboxFailureTransition.RETRY_SCHEDULED
                ? aiReportStateService.markPendingForRetry(aiReportId)
                : aiReportStateService.failGeneration(aiReportId, normalizedFailureReason);
        return AiReportGenerationResult.applied(response);
    }

    private String normalizeFailureReason(String failureReason) {
        if (failureReason == null || failureReason.isBlank()) {
            return "AI 리포트 생성에 실패했습니다.";
        }
        return failureReason;
    }
}
