package com.goldenhamster.whatif.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "outbox", name = "scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class AiSummaryOutboxScheduler {

    private final AiSummaryOutboxProcessor aiSummaryOutboxProcessor;

    @Scheduled(fixedDelayString = "${outbox.polling-delay:5s}")
    public void process() {
        aiSummaryOutboxProcessor.processAvailableEvents();
    }
}
