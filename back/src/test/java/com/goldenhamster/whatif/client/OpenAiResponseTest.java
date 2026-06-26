package com.goldenhamster.whatif.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import java.util.List;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class OpenAiResponseTest {

    @Test
    void output_text가_있으면_그_값을_반환한다() {
        OpenAiResponse response = new OpenAiResponse(
                "AI 리포트",
                List.of(new OpenAiResponse.OpenAiOutput(List.of(
                        new OpenAiResponse.OpenAiContent("output_text", "fallback")
                )))
        );

        String outputText = response.extractOutputText();

        assertThat(outputText).isEqualTo("AI 리포트");
    }

    @Test
    void output_text가_없으면_output_content_text를_반환한다() {
        OpenAiResponse response = new OpenAiResponse(
                null,
                List.of(new OpenAiResponse.OpenAiOutput(List.of(
                        new OpenAiResponse.OpenAiContent("output_text", "content 리포트")
                )))
        );

        String outputText = response.extractOutputText();

        assertThat(outputText).isEqualTo("content 리포트");
    }

    @Test
    void 리포트_내용이_없으면_예외가_발생한다() {
        OpenAiResponse response = new OpenAiResponse(
                null,
                List.of(new OpenAiResponse.OpenAiOutput(List.of(
                        new OpenAiResponse.OpenAiContent("output_text", " ")
                )))
        );

        assertThatThrownBy(response::extractOutputText)
                .isInstanceOf(AiReportClientException.class)
                .hasMessage("OpenAI 응답에서 리포트 내용을 찾을 수 없습니다.");
    }
}
