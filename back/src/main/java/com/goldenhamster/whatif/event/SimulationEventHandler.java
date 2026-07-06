package com.goldenhamster.whatif.event;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.exception.ai.AiSummaryGenerationInProgressException;
import com.goldenhamster.whatif.service.AiSummaryGenerateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class SimulationEventHandler {

    private final AiSummaryGenerateService aiSummaryGenerateService;

    @Async(AsyncConfig.AI_SUMMARY_TASK_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handle(SimulationEndedEvent event) {
        try {
            aiSummaryGenerateService.generateSummary(event.userId(), event.simulationId());
        } catch (AiSummaryGenerationInProgressException exception) {
            log.warn(
                    "AI summary generation already in progress",
                    kv("event", "ai_summary_generation_already_in_progress"),
                    kv("user_id", event.userId()),
                    kv("simulation_id", event.simulationId()),
                    exception
            );
        }
    }
}
