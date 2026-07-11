package com.goldenhamster.whatif.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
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

    @Test
    void usage의_입력_출력_reasoning_token을_역직렬화한다() throws Exception {
        OpenAiResponse response = new ObjectMapper().readValue("""
                {
                  "id": "resp_test",
                  "model": "gpt-5-mini-2025-08-07",
                  "output_text": "AI 리포트",
                  "usage": {
                    "input_tokens": 29293,
                    "input_tokens_details": {
                      "cached_tokens": 1024
                    },
                    "output_tokens": 2048,
                    "output_tokens_details": {
                      "reasoning_tokens": 512
                    },
                    "total_tokens": 31341
                  }
                }
                """, OpenAiResponse.class);

        assertThat(response.id()).isEqualTo("resp_test");
        assertThat(response.model()).isEqualTo("gpt-5-mini-2025-08-07");
        assertThat(response.usage().inputTokens()).isEqualTo(29293L);
        assertThat(response.usage().cachedTokens()).isEqualTo(1024L);
        assertThat(response.usage().outputTokens()).isEqualTo(2048L);
        assertThat(response.usage().reasoningTokens()).isEqualTo(512L);
        assertThat(response.usage().totalTokens()).isEqualTo(31341L);
    }
}
