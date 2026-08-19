package com.goldenhamster.whatif.dto.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.entity.AiReportStatus;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportGenerationStateTest {

    @Test
    void 최초_PENDING은_접수_대기_상태다() {
        assertThat(AiReportGenerationState.from(
                AiReportStatus.PENDING,
                OutboxEventStatus.PENDING,
                0
        )).isEqualTo(AiReportGenerationState.QUEUED);
    }

    @Test
    void 선점된_PENDING은_생성_상태다() {
        assertThat(AiReportGenerationState.from(
                AiReportStatus.PENDING,
                OutboxEventStatus.PROCESSING,
                0
        )).isEqualTo(AiReportGenerationState.GENERATING);
    }

    @Test
    void 실패후_PENDING은_자동_재시도_대기_상태다() {
        assertThat(AiReportGenerationState.from(
                AiReportStatus.PENDING,
                OutboxEventStatus.PENDING,
                1
        )).isEqualTo(AiReportGenerationState.RETRY_WAITING);
    }

    @Test
    void 리포트의_최종_상태를_outbox보다_우선한다() {
        assertThat(AiReportGenerationState.from(
                AiReportStatus.COMPLETED,
                OutboxEventStatus.PROCESSING,
                0
        )).isEqualTo(AiReportGenerationState.COMPLETED);
        assertThat(AiReportGenerationState.from(
                AiReportStatus.FAILED,
                OutboxEventStatus.PENDING,
                1
        )).isEqualTo(AiReportGenerationState.FAILED);
    }
}
