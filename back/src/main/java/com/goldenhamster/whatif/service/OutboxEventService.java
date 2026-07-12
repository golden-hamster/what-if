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
import java.util.Collection;
import java.util.List;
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
    public List<OutboxEventJob> claimProcessableEvents(
            int requestedCount,
            Collection<Long> excludedEventIds
    ) {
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
                normalizeExcludedEventIds(excludedEventIds),
                PageRequest.of(0, claimCount)
        );

        return events.stream()
                .map(event -> claim(event, now))
                .toList();
    }

    private List<Long> normalizeExcludedEventIds(Collection<Long> excludedEventIds) {
        if (excludedEventIds == null || excludedEventIds.isEmpty()) {
            return List.of(Long.MIN_VALUE);
        }
        return List.copyOf(excludedEventIds);
    }

    @Transactional
    public void complete(Long outboxEventId) {
        OutboxEvent outboxEvent = getOutboxEvent(outboxEventId);
        outboxEvent.complete(LocalDateTime.now());
        log.info(
                "Outbox event completed",
                kv("event", "outbox_event_completed"),
                kv("outbox_event_id", outboxEvent.getId()),
                kv("event_type", outboxEvent.getEventType())
        );
    }

    @Transactional
    public void failOrRetry(Long outboxEventId, String failureReason, boolean retryable) {
        OutboxEvent outboxEvent = getOutboxEvent(outboxEventId);
        String normalizedFailureReason = normalizeFailureReason(failureReason);
        if (!retryable || outboxEvent.getRetryCount() + 1 >= outboxProperties.maxRetryCount()) {
            outboxEvent.fail(normalizedFailureReason, LocalDateTime.now());
            log.warn(
                    "Outbox event failed",
                    kv("event", "outbox_event_failed"),
                    kv("outbox_event_id", outboxEvent.getId()),
                    kv("event_type", outboxEvent.getEventType()),
                    kv("retry_count", outboxEvent.getRetryCount())
            );
            return;
        }

        LocalDateTime nextRetryAt = LocalDateTime.now().plus(outboxProperties.retryDelay());
        outboxEvent.retry(normalizedFailureReason, nextRetryAt);
        log.warn(
                "Outbox event retry scheduled",
                kv("event", "outbox_event_retry_scheduled"),
                kv("outbox_event_id", outboxEvent.getId()),
                kv("event_type", outboxEvent.getEventType()),
                kv("retry_count", outboxEvent.getRetryCount()),
                kv("next_retry_at", outboxEvent.getNextRetryAt())
        );
    }

    @Transactional
    public void postpone(Long outboxEventId, String failureReason) {
        OutboxEvent outboxEvent = getOutboxEvent(outboxEventId);
        LocalDateTime nextRetryAt = LocalDateTime.now().plus(outboxProperties.retryDelay());
        outboxEvent.postpone(normalizeFailureReason(failureReason), nextRetryAt);
        log.info(
                "Outbox event postponed",
                kv("event", "outbox_event_postponed"),
                kv("outbox_event_id", outboxEvent.getId()),
                kv("event_type", outboxEvent.getEventType()),
                kv("next_retry_at", outboxEvent.getNextRetryAt())
        );
    }

    private OutboxEventJob claim(OutboxEvent outboxEvent, LocalDateTime now) {
        boolean recoveredFromProcessing = outboxEvent.isProcessing();
        outboxEvent.claim(now);
        log.info(
                "Outbox event claimed",
                kv("event", "outbox_event_claimed"),
                kv("outbox_event_id", outboxEvent.getId()),
                kv("event_type", outboxEvent.getEventType()),
                kv("recovered_from_processing", recoveredFromProcessing)
        );
        return OutboxEventJob.of(outboxEvent, recoveredFromProcessing);
    }

    private OutboxEvent getOutboxEvent(Long outboxEventId) {
        return outboxEventRepository.findById(outboxEventId)
                .orElseThrow(() -> new IllegalStateException("Outbox event를 찾을 수 없습니다."));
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
