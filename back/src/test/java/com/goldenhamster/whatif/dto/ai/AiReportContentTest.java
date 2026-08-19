package com.goldenhamster.whatif.dto.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.support.TestTags;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportContentTest {

    @Test
    void 문장_뒤에_분리되어_붙은_세미콜론을_제거한다() {
        AiReportContent content = new AiReportContent(
                "핵심 평가 ;",
                "종합 평가. ;",
                "패턴 분석. ;",
                List.of()
        );

        assertThat(content.overallHeadline()).isEqualTo("핵심 평가");
        assertThat(content.overallAssessment()).isEqualTo("종합 평가.");
        assertThat(content.tradingPatternAnalysis()).isEqualTo("패턴 분석.");
    }
}
