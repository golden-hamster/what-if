package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.AiReportRequestedPayload;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
    public Long createAiReportRequested(Long userId, Long simulationId) {
        OutboxEvent outboxEvent = outboxEventRepository.save(OutboxEvent.create(
                OutboxEventType.AI_REPORT_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulationId,
                writePayload(AiReportRequestedPayload.of(userId, simulationId)),
                LocalDateTime.now()
        ));
        log.info(
                "Outbox event created",
                kv("event", "outbox_event_created"),
                kv("outbox_event_id", outboxEvent.getId()),
                kv("event_type", outboxEvent.getEventType()),
                kv("aggregate_type", outboxEvent.getAggregateType()),
                kv("aggregate_id", outboxEvent.getAggregateId())
        );
        return outboxEvent.getId();
    }

    @Transactional
    public Long restartAiReportRequested(Long userId, Long simulationId) {
        OutboxEvent outboxEvent = outboxEventRepository
                .findByEventTypeAndAggregateTypeAndAggregateId(
                        OutboxEventType.AI_REPORT_REQUESTED,
                        AGGREGATE_TYPE_SIMULATION,
                        simulationId
                )
                .orElseGet(() -> OutboxEvent.create(
                        OutboxEventType.AI_REPORT_REQUESTED,
                        AGGREGATE_TYPE_SIMULATION,
                        simulationId,
                        writePayload(AiReportRequestedPayload.of(userId, simulationId)),
                        LocalDateTime.now()
                ));
        outboxEvent.restart(LocalDateTime.now());
        OutboxEvent saved = outboxEventRepository.save(outboxEvent);
        log.info(
                "AI report Outbox event restarted",
                kv("event", "outbox_event_restarted"),
                kv("outbox_event_id", saved.getId()),
                kv("aggregate_id", simulationId)
        );
        return saved.getId();
    }

    @Transactional
    public Optional<OutboxEventJob> claimPendingEvent(Long outboxEventId) {
        LocalDateTime now = LocalDateTime.now();
        return outboxEventRepository.findByIdForUpdate(outboxEventId)
                .filter(OutboxEvent::isPending)
                .filter(event -> !event.getNextRetryAt().isAfter(now))
                .map(event -> claim(event, now));
    }

    @Transactional
    public List<OutboxEventJob> claimProcessableEvents(int limit) {
        if (limit < 1) {
            return List.of();
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime processingTimeoutThreshold = now.minus(outboxProperties.processingTimeout());
        List<OutboxEvent> processableEvents = new ArrayList<>(limit);
        processableEvents.addAll(outboxEventRepository.findStaleProcessingEvents(
                OutboxEventStatus.PROCESSING.name(),
                processingTimeoutThreshold,
                limit
        ));

        int remaining = limit - processableEvents.size();
        if (remaining > 0) {
            processableEvents.addAll(outboxEventRepository.findPendingEvents(
                    OutboxEventStatus.PENDING.name(),
                    now,
                    remaining
            ));
        }

        return processableEvents.stream()
                .map(processableEvent -> claim(processableEvent, now))
                .toList();
    }

    public boolean hasProcessableEvents() {
        LocalDateTime now = LocalDateTime.now();
        return outboxEventRepository.existsByStatusAndNextRetryAtLessThanEqual(
                OutboxEventStatus.PENDING,
                now
        ) || outboxEventRepository.existsByStatusAndProcessingStartedAtLessThanEqual(
                OutboxEventStatus.PROCESSING,
                now.minus(outboxProperties.processingTimeout())
        );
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
    public boolean releaseClaim(Long outboxEventId, long fencingToken) {
        int updatedRowCount = outboxEventRepository.releaseIfOwned(
                outboxEventId,
                fencingToken,
                OutboxEventStatus.PROCESSING,
                OutboxEventStatus.PENDING
        );
        if (updatedRowCount == 0) {
            logStaleTransition(outboxEventId, fencingToken, "RELEASE");
            return false;
        }
        log.info(
                "Outbox event claim released",
                kv("event", "outbox_event_claim_released"),
                kv("outbox_event_id", outboxEventId),
                kv("fencing_token", fencingToken)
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
        log.debug(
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

    private String writePayload(AiReportRequestedPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Outbox event payload 직렬화에 실패했습니다.", exception);
        }
    }
}
