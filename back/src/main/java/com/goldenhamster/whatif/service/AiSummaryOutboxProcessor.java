package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.outbox.AiSummaryRequestedPayload;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.exception.ai.AiSummaryGenerationInProgressException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiSummaryOutboxProcessor {

    private final OutboxEventService outboxEventService;
    private final AiSummaryGenerateService aiSummaryGenerateService;
    private final ObjectMapper objectMapper;

    public void processAvailableEvents() {
        List<OutboxEventJob> jobs = outboxEventService.claimProcessableEvents();
        for (OutboxEventJob job : jobs) {
            process(job);
        }
    }

    private void process(OutboxEventJob job) {
        if (job.eventType() != OutboxEventType.AI_SUMMARY_REQUESTED) {
            outboxEventService.failOrRetry(job.eventId(), "지원하지 않는 Outbox event type입니다.", false);
            return;
        }

        try {
            AiSummaryRequestedPayload payload = readPayload(job.payload());
            AiSummaryGenerationResult result = aiSummaryGenerateService.generateSummaryFromOutbox(
                    payload.userId(),
                    payload.simulationId(),
                    job.recoveredFromProcessing()
            );
            if (result.isCompleted()) {
                outboxEventService.complete(job.eventId());
                return;
            }

            outboxEventService.failOrRetry(
                    job.eventId(),
                    result.response().failureReason(),
                    result.isRetryableFailure()
            );
        } catch (AiSummaryGenerationInProgressException exception) {
            outboxEventService.postpone(job.eventId(), exception.getMessage());
        } catch (JsonProcessingException exception) {
            outboxEventService.failOrRetry(job.eventId(), "Outbox event payload 역직렬화에 실패했습니다.", false);
        } catch (RuntimeException exception) {
            log.error(
                    "Outbox event processing failed unexpectedly",
                    kv("event", "outbox_event_unexpected_failure"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    exception
            );
            outboxEventService.failOrRetry(job.eventId(), exception.getMessage(), true);
        }
    }

    private AiSummaryRequestedPayload readPayload(String payload) throws JsonProcessingException {
        return objectMapper.readValue(payload, AiSummaryRequestedPayload.class);
    }
}
