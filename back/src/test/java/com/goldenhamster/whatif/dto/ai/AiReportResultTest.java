package com.goldenhamster.whatif.dto.ai;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.support.TestTags;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportResultTest {

    @Test
    void 모든_거래_번호가_정확히_한번씩_있으면_통과한다() {
        AiReportResult result = result(evaluation(1), evaluation(2));

        assertThatCode(() -> result.validateTradeNumbers(2)).doesNotThrowAnyException();
    }

    @Test
    void 거래_평가가_누락되면_거부한다() {
        AiReportResult result = result(evaluation(1));

        assertThatThrownBy(() -> result.validateTradeNumbers(2))
                .isInstanceOf(AiReportClientException.class)
                .hasMessage("OpenAI 응답의 거래별 평가가 입력 거래와 일치하지 않습니다.");
    }

    @Test
    void 거래_번호가_중복되거나_범위를_벗어나면_거부한다() {
        AiReportResult result = result(evaluation(1), evaluation(1), evaluation(3));

        assertThatThrownBy(() -> result.validateTradeNumbers(3))
                .isInstanceOf(AiReportClientException.class);
    }

    private AiReportResult result(AiTradeEvaluationContent... evaluations) {
        return AiReportResult.withoutCitations(new AiReportContent(
                "핵심 평가",
                "종합 평가",
                "패턴 분석",
                List.of(evaluations)
        ));
    }

    private AiTradeEvaluationContent evaluation(int tradeNumber) {
        return new AiTradeEvaluationContent(
                tradeNumber,
                "한줄 평가",
                "상세 평가",
                null,
                null,
                null
        );
    }
}
