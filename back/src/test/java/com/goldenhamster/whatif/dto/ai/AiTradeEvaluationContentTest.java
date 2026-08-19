package com.goldenhamster.whatif.dto.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiTradeEvaluationContentTest {

    @Test
    void 참고_근거가_구두점만_있으면_null로_정규화한다() {
        AiTradeEvaluationContent content = new AiTradeEvaluationContent(
                1,
                "한 줄 평가",
                "상세 평가",
                "; ;",
                null,
                null
        );

        assertThat(content.referenceBasis()).isNull();
    }

    @Test
    void 의미가_있는_선택_텍스트는_공백만_제거한다() {
        AiTradeEvaluationContent content = new AiTradeEvaluationContent(
                1,
                "한 줄 평가",
                "상세 평가",
                "  레버리지 원칙을 참고했다.  ",
                "  반감기  ",
                "  블록 보상이 감소했다.  "
        );

        assertThat(content.referenceBasis()).isEqualTo("레버리지 원칙을 참고했다.");
        assertThat(content.marketEventTitle()).isEqualTo("반감기");
        assertThat(content.marketEventContext()).isEqualTo("블록 보상이 감소했다.");
    }

    @Test
    void 문장_뒤에_분리되어_붙은_세미콜론을_제거한다() {
        AiTradeEvaluationContent content = new AiTradeEvaluationContent(
                1,
                "한 줄 평가 ;",
                "상세 평가. ;",
                "전문 자료를 참고했다. ;",
                null,
                null
        );

        assertThat(content.oneLineAssessment()).isEqualTo("한 줄 평가");
        assertThat(content.assessment()).isEqualTo("상세 평가.");
        assertThat(content.referenceBasis()).isEqualTo("전문 자료를 참고했다.");
    }
}
