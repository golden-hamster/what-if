package com.goldenhamster.whatif.event;

import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.service.AiReportOutboxExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class AiReportOutboxEventHandler {

    private final AiReportOutboxExecutionService executionService;
    private final OutboxProperties outboxProperties;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleCommitted(AiReportOutboxCreatedEvent event) {
        if (!outboxProperties.workerEnabled()) {
            event.reservation().release();
            return;
        }
        executionService.submitPending(event.outboxEventId(), event.reservation());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void handleRolledBack(AiReportOutboxCreatedEvent event) {
        event.reservation().release();
    }
}
