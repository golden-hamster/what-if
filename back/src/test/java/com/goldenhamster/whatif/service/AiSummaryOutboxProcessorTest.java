package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class AiSummaryOutboxProcessorTest {

    private static final String REJECTION_REASON = "Outbox worker가 종료 중이어서 작업 실행을 연기합니다.";

    @Mock
    private OutboxEventService outboxEventService;

    @Mock
    private AiSummaryGenerateService aiSummaryGenerateService;

    @Mock
    private ObjectMapper objectMapper;

    private AiSummaryOutboxProcessor aiSummaryOutboxProcessor;

    @BeforeEach
    void setUp() {
        Executor rejectingExecutor = command -> {
            throw new RejectedExecutionException("executor is shutting down");
        };
        OutboxProperties outboxProperties = new OutboxProperties(
                10,
                1,
                3,
                Duration.ofSeconds(5),
                Duration.ofMinutes(5),
                Duration.ofSeconds(130)
        );
        aiSummaryOutboxProcessor = new AiSummaryOutboxProcessor(
                outboxEventService,
                aiSummaryGenerateService,
                objectMapper,
                rejectingExecutor,
                outboxProperties
        );
    }

    @Test
    void executor가_task를_거부하면_event를_뒤로_미루고_slot을_반환한다() {
        OutboxEventJob job = new OutboxEventJob(
                1L,
                OutboxEventType.AI_SUMMARY_REQUESTED,
                "{}",
                1L,
                0,
                LocalDateTime.now(),
                false
        );
        when(outboxEventService.claimProcessableEvents(1)).thenReturn(List.of(job));

        assertThatCode(aiSummaryOutboxProcessor::processAvailableEvents).doesNotThrowAnyException();
        assertThatCode(aiSummaryOutboxProcessor::processAvailableEvents).doesNotThrowAnyException();

        verify(outboxEventService, times(2)).claimProcessableEvents(1);
        verify(outboxEventService, times(2)).postpone(1L, 1L, REJECTION_REASON);
    }
}
