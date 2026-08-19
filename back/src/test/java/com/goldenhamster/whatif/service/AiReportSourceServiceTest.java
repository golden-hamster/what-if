package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.goldenhamster.whatif.client.OpenAiSourceFileClient;
import com.goldenhamster.whatif.dto.ai.response.AiReportSourceContentResponse;
import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportSourceServiceTest {

    @Mock
    private AiReportService aiReportService;

    @Mock
    private OpenAiSourceFileClient openAiSourceFileClient;

    @InjectMocks
    private AiReportSourceService aiReportSourceService;

    @Test
    void 접근이_허용된_인용의_Markdown_원문을_반환한다() {
        given(aiReportService.getSourceTarget(1L, 2L, "file_strategy"))
                .willReturn(new AiReportSourceTarget("file_strategy", "strategy.md", "전략 자료"));
        given(openAiSourceFileClient.getContent("file_strategy")).willReturn("""
                ---
                title: 전략 자료
                language: ko
                tags: [strategy]
                ---

                # 전략 자료

                본문
                """);

        AiReportSourceContentResponse response = aiReportSourceService.getContent(
                1L,
                2L,
                "file_strategy"
        );

        assertThat(response.fileId()).isEqualTo("file_strategy");
        assertThat(response.filename()).isEqualTo("strategy.md");
        assertThat(response.title()).isEqualTo("전략 자료");
        assertThat(response.content()).isEqualTo("# 전략 자료\n\n본문\n");
    }
}
