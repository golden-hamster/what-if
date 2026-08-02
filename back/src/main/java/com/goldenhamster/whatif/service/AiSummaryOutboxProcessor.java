package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.outbox.AiSummaryRequestedPayload;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AiSummaryOutboxProcessor {

    private final OutboxEventService outboxEventService;
    private final AiSummaryGenerateService aiSummaryGenerateService;
    private final ObjectMapper objectMapper;

    public AiSummaryOutboxProcessor(
            OutboxEventService outboxEventService,
            AiSummaryGenerateService aiSummaryGenerateService,
            ObjectMapper objectMapper
    ) {
        this.outboxEventService = outboxEventService;
        this.aiSummaryGenerateService = aiSummaryGenerateService;
        this.objectMapper = objectMapper;
    }

    public boolean processNextEvent() {
        return outboxEventService.claimOneProcessableEvent()
                .map(this::execute)
                .orElse(false);
    }

    private boolean execute(OutboxEventJob job) {
        try {
            log.info(
                    "Outbox event execution started",
                    kv("event", "outbox_event_execution_started"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken())
            );
            process(job);
        } catch (RuntimeException exception) {
            log.error(
                    "Outbox event execution escaped error handling",
                    kv("event", "outbox_event_execution_unhandled_failure"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken()),
                    exception
            );
        } finally {
            log.info(
                    "Outbox event execution finished",
                    kv("event", "outbox_event_execution_finished"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken())
            );
        }
        return true;
    }

    private void process(OutboxEventJob job) {
        if (job.eventType() != OutboxEventType.AI_SUMMARY_REQUESTED) {
            outboxEventService.failOrRetry(
                    job.eventId(),
                    job.fencingToken(),
                    "지원하지 않는 Outbox event type입니다.",
                    false
            );
            return;
        }

        try {
            AiSummaryRequestedPayload payload = objectMapper.readValue(
                    job.payload(),
                    AiSummaryRequestedPayload.class
            );
            aiSummaryGenerateService.generateSummaryFromOutbox(
                    job.eventId(),
                    job.fencingToken(),
                    payload.userId(),
                    payload.simulationId()
            );
        } catch (JsonProcessingException exception) {
            outboxEventService.failOrRetry(
                    job.eventId(),
                    job.fencingToken(),
                    "Outbox event payload 역직렬화에 실패했습니다.",
                    false
            );
        }
    }
}
