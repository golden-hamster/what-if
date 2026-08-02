package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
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

    @Mock
    private OutboxEventService outboxEventService;

    @Mock
    private AiSummaryGenerateService aiSummaryGenerateService;

    private AiSummaryOutboxProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new AiSummaryOutboxProcessor(
                outboxEventService,
                aiSummaryGenerateService,
                new ObjectMapper()
        );
    }

    @Test
    void 처리할_event가_없으면_false를_반환한다() {
        when(outboxEventService.claimOneProcessableEvent()).thenReturn(Optional.empty());

        assertThat(processor.processNextEvent()).isFalse();

        verifyNoInteractions(aiSummaryGenerateService);
    }
}
