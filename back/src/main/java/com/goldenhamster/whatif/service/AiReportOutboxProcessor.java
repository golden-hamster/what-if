package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.outbox.AiReportRequestedPayload;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AiReportOutboxProcessor {

    private final OutboxEventService outboxEventService;
    private final AiReportGenerateService aiReportGenerateService;
    private final ObjectMapper objectMapper;

    public AiReportOutboxProcessor(
            OutboxEventService outboxEventService,
            AiReportGenerateService aiReportGenerateService,
            ObjectMapper objectMapper
    ) {
        this.outboxEventService = outboxEventService;
        this.aiReportGenerateService = aiReportGenerateService;
        this.objectMapper = objectMapper;
    }

    public void process(OutboxEventJob job) {
        try {
            log.debug(
                    "Outbox event execution started",
                    kv("event", "outbox_event_execution_started"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken())
            );
            processClaimedEvent(job);
        } catch (RuntimeException exception) {
            log.error(
                    "Outbox event execution failed unexpectedly",
                    kv("event", "outbox_event_execution_failed"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken()),
                    exception
            );
            outboxEventService.failOrRetry(
                    job.eventId(),
                    job.fencingToken(),
                    exception.getMessage(),
                    true
            );
        } finally {
            log.debug(
                    "Outbox event execution finished",
                    kv("event", "outbox_event_execution_finished"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken())
            );
        }
    }

    private void processClaimedEvent(OutboxEventJob job) {
        if (job.eventType() != OutboxEventType.AI_REPORT_REQUESTED) {
            outboxEventService.failOrRetry(
                    job.eventId(),
                    job.fencingToken(),
                    "지원하지 않는 Outbox event type입니다.",
                    false
            );
            return;
        }

        try {
            AiReportRequestedPayload payload = objectMapper.readValue(
                    job.payload(),
                    AiReportRequestedPayload.class
            );
            aiReportGenerateService.generateSummaryFromOutbox(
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
