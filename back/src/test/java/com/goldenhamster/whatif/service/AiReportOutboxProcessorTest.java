package com.goldenhamster.whatif.service;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportOutboxProcessorTest {

    @Mock
    private OutboxEventService outboxEventService;

    @Mock
    private AiReportGenerateService aiReportGenerateService;

    private AiReportOutboxProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new AiReportOutboxProcessor(
                outboxEventService,
                aiReportGenerateService,
                new ObjectMapper()
        );
    }

    @Test
    void 잘못된_payload는_AI를_호출하지_않고_재시도_불가능한_실패로_처리한다() {
        OutboxEventJob job = new OutboxEventJob(
                1L,
                OutboxEventType.AI_REPORT_REQUESTED,
                "{",
                2L
        );

        processor.process(job);

        verify(outboxEventService).failOrRetry(
                1L,
                2L,
                "Outbox event payload 역직렬화에 실패했습니다.",
                false
        );
        verifyNoInteractions(aiReportGenerateService);
    }

    @Test
    void 예상하지_못한_처리_예외는_즉시_재시도_가능한_실패로_처리한다() {
        OutboxEventJob job = new OutboxEventJob(
                1L,
                OutboxEventType.AI_REPORT_REQUESTED,
                "{\"userId\":10,\"simulationId\":20}",
                2L
        );
        doThrow(new IllegalStateException("unexpected failure"))
                .when(aiReportGenerateService)
                .generateSummaryFromOutbox(1L, 2L, 10L, 20L);

        processor.process(job);

        verify(outboxEventService).failOrRetry(
                1L,
                2L,
                "unexpected failure",
                true
        );
    }
}
