package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.AiSummaryRequestedPayload;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OutboxEventService {

    private static final String AGGREGATE_TYPE_SIMULATION = "SIMULATION";

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxProperties outboxProperties;
    private final ObjectMapper objectMapper;

    @Transactional
    public void createAiSummaryRequested(Long userId, Long simulationId) {
        OutboxEvent outboxEvent = outboxEventRepository.save(OutboxEvent.create(
                OutboxEventType.AI_SUMMARY_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulationId,
                writePayload(AiSummaryRequestedPayload.of(userId, simulationId)),
                LocalDateTime.now().minusSeconds(1)
        ));
        log.info(
                "Outbox event created",
                kv("event", "outbox_event_created"),
                kv("outbox_event_id", outboxEvent.getId()),
                kv("event_type", outboxEvent.getEventType()),
                kv("aggregate_type", outboxEvent.getAggregateType()),
                kv("aggregate_id", outboxEvent.getAggregateId())
        );
    }

    @Transactional
    public List<OutboxEventJob> claimProcessableEvents(int requestedCount) {
        int claimCount = Math.min(requestedCount, outboxProperties.batchSize());
        if (claimCount < 1) {
            return List.of();
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime processableNow = now.plusNanos(999_999);
        LocalDateTime processingTimeoutThreshold = now.minus(outboxProperties.processingTimeout());
        List<OutboxEvent> events = outboxEventRepository.findProcessableEvents(
                OutboxEventStatus.PENDING,
                OutboxEventStatus.PROCESSING,
                processableNow,
                processingTimeoutThreshold,
                PageRequest.of(0, claimCount)
        );

        return events.stream()
                .map(event -> claim(event, now))
                .toList();
    }

    @Transactional
    public boolean complete(Long outboxEventId, long fencingToken) {
        int updatedRowCount = outboxEventRepository.completeIfOwned(
                outboxEventId,
                fencingToken,
                OutboxEventStatus.PROCESSING,
                OutboxEventStatus.COMPLETED,
                LocalDateTime.now()
        );
        if (updatedRowCount == 0) {
            logStaleTransition(outboxEventId, fencingToken, "COMPLETE");
            return false;
        }
        log.info(
                "Outbox event completed",
                kv("event", "outbox_event_completed"),
                kv("outbox_event_id", outboxEventId),
                kv("fencing_token", fencingToken)
        );
        return true;
    }

    @Transactional
    public OutboxFailureTransition failOrRetry(
            Long outboxEventId,
            long fencingToken,
            String failureReason,
            boolean retryable
    ) {
        Optional<Integer> retryCount = outboxEventRepository.findRetryCountIfOwned(
                outboxEventId,
                fencingToken,
                OutboxEventStatus.PROCESSING
        );
        if (retryCount.isEmpty()) {
            logStaleTransition(outboxEventId, fencingToken, "FAIL_OR_RETRY");
            return OutboxFailureTransition.STALE;
        }

        String normalizedFailureReason = normalizeFailureReason(failureReason);
        int nextRetryCount = retryCount.get() + 1;
        if (!retryable || nextRetryCount >= outboxProperties.maxRetryCount()) {
            int updatedRowCount = outboxEventRepository.failIfOwned(
                    outboxEventId,
                    fencingToken,
                    OutboxEventStatus.PROCESSING,
                    OutboxEventStatus.FAILED,
                    normalizedFailureReason,
                    LocalDateTime.now()
            );
            if (updatedRowCount == 0) {
                logStaleTransition(outboxEventId, fencingToken, "FAIL");
                return OutboxFailureTransition.STALE;
            }
            log.warn(
                    "Outbox event failed",
                    kv("event", "outbox_event_failed"),
                    kv("outbox_event_id", outboxEventId),
                    kv("fencing_token", fencingToken),
                    kv("retry_count", nextRetryCount)
            );
            return OutboxFailureTransition.FAILED;
        }

        LocalDateTime nextRetryAt = LocalDateTime.now().plus(outboxProperties.retryDelay());
        int updatedRowCount = outboxEventRepository.retryIfOwned(
                outboxEventId,
                fencingToken,
                OutboxEventStatus.PROCESSING,
                OutboxEventStatus.PENDING,
                normalizedFailureReason,
                nextRetryAt
        );
        if (updatedRowCount == 0) {
            logStaleTransition(outboxEventId, fencingToken, "RETRY");
            return OutboxFailureTransition.STALE;
        }
        log.warn(
                "Outbox event retry scheduled",
                kv("event", "outbox_event_retry_scheduled"),
                kv("outbox_event_id", outboxEventId),
                kv("fencing_token", fencingToken),
                kv("retry_count", nextRetryCount),
                kv("next_retry_at", nextRetryAt)
        );
        return OutboxFailureTransition.RETRY_SCHEDULED;
    }

    @Transactional
    public boolean postpone(Long outboxEventId, long fencingToken, String failureReason) {
        LocalDateTime nextRetryAt = LocalDateTime.now().plus(outboxProperties.retryDelay());
        int updatedRowCount = outboxEventRepository.postponeIfOwned(
                outboxEventId,
                fencingToken,
                OutboxEventStatus.PROCESSING,
                OutboxEventStatus.PENDING,
                normalizeFailureReason(failureReason),
                nextRetryAt
        );
        if (updatedRowCount == 0) {
            logStaleTransition(outboxEventId, fencingToken, "POSTPONE");
            return false;
        }
        log.info(
                "Outbox event postponed",
                kv("event", "outbox_event_postponed"),
                kv("outbox_event_id", outboxEventId),
                kv("fencing_token", fencingToken),
                kv("next_retry_at", nextRetryAt)
        );
        return true;
    }

    private OutboxEventJob claim(OutboxEvent outboxEvent, LocalDateTime now) {
        if (outboxEvent.isProcessing()) {
            log.info(
                    "Stale Outbox event reclaimed",
                    kv("event", "outbox_stale_event_reclaimed"),
                    kv("outbox_event_id", outboxEvent.getId()),
                    kv("event_type", outboxEvent.getEventType()),
                    kv("previous_fencing_token", outboxEvent.getFencingToken()),
                    kv("previous_processing_started_at", outboxEvent.getProcessingStartedAt())
            );
        }
        outboxEvent.claim(now);
        log.info(
                "Outbox event claimed",
                kv("event", "outbox_event_claimed"),
                kv("outbox_event_id", outboxEvent.getId()),
                kv("event_type", outboxEvent.getEventType()),
                kv("fencing_token", outboxEvent.getFencingToken())
        );
        return OutboxEventJob.of(outboxEvent);
    }

    private void logStaleTransition(Long outboxEventId, long fencingToken, String transition) {
        log.info(
                "Stale Outbox worker result discarded",
                kv("event", "outbox_stale_result_discarded"),
                kv("outbox_event_id", outboxEventId),
                kv("fencing_token", fencingToken),
                kv("attempted_transition", transition)
        );
    }

    private String normalizeFailureReason(String failureReason) {
        if (failureReason == null || failureReason.isBlank()) {
            return "Outbox event 처리에 실패했습니다.";
        }
        return failureReason;
    }

    private String writePayload(AiSummaryRequestedPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Outbox event payload 직렬화에 실패했습니다.", exception);
        }
    }
}
