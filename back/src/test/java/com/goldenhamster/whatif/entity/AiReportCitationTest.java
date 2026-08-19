package com.goldenhamster.whatif.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportCitationTest {

    @Test
    void WhatIf_GitHub_URL은_사용자에게_노출하지_않고_Markdown_내용을_제공한다() {
        AiReportCitation citation = citation(
                "strategy.md",
                "https://github.com/golden-hamster/whatif/blob/main/rag/strategy.md",
                "strategy"
        );

        assertThat(citation.getPublicSourceUrl()).isNull();
        assertThat(citation.isContentAvailable()).isTrue();
    }

    @Test
    void 외부_출처_URL이_있으면_원문_링크를_제공하고_Markdown_내용은_제공하지_않는다() {
        AiReportCitation citation = citation(
                "strategy.md",
                "https://www.cftc.gov/risk.pdf",
                "strategy"
        );

        assertThat(citation.getPublicSourceUrl()).isEqualTo("https://www.cftc.gov/risk.pdf");
        assertThat(citation.isContentAvailable()).isFalse();
    }

    @Test
    void 내부_Markdown은_URL과_내용을_모두_제공하지_않는다() {
        AiReportCitation citation = citation("internal.md", null, " INTERNAL ");

        assertThat(citation.getPublicSourceUrl()).isNull();
        assertThat(citation.isContentAvailable()).isFalse();
    }

    private AiReportCitation citation(String filename, String sourceUrl, String documentType) {
        return AiReportCitation.create(
                AiReport.pending(org.mockito.Mockito.mock(Simulation.class)),
                "file_test",
                filename,
                "테스트 자료",
                "WhatIf",
                sourceUrl,
                documentType,
                null,
                "ko"
        );
    }
}
