package com.goldenhamster.whatif.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import java.util.List;
import org.springframework.util.StringUtils;

record OpenAiResponse(
        String id,
        String model,
        @JsonProperty("output_text") String outputText,
        List<OpenAiOutput> output,
        OpenAiUsage usage
) {

    OpenAiResponse(String outputText, List<OpenAiOutput> output) {
        this(null, null, outputText, output, null);
    }

    String extractOutputText() {
        if (StringUtils.hasText(outputText)) {
            return outputText;
        }

        if (output != null) {
            return output.stream()
                    .filter(openAiOutput -> openAiOutput.content() != null)
                    .flatMap(openAiOutput -> openAiOutput.content().stream())
                    .filter(openAiContent -> StringUtils.hasText(openAiContent.text()))
                    .findFirst()
                    .map(OpenAiContent::text)
                    .orElseThrow(() -> new AiReportClientException("OpenAI 응답에서 리포트 내용을 찾을 수 없습니다."));
        }

        throw new AiReportClientException("OpenAI 응답에서 리포트 내용을 찾을 수 없습니다.");
    }

    record OpenAiOutput(
            List<OpenAiContent> content
    ) {
    }

    record OpenAiContent(
            String type,
            String text
    ) {
    }

    record OpenAiUsage(
            @JsonProperty("input_tokens") Long inputTokens,
            @JsonProperty("input_tokens_details") OpenAiInputTokenDetails inputTokenDetails,
            @JsonProperty("output_tokens") Long outputTokens,
            @JsonProperty("output_tokens_details") OpenAiOutputTokenDetails outputTokenDetails,
            @JsonProperty("total_tokens") Long totalTokens
    ) {

        Long cachedTokens() {
            return inputTokenDetails == null ? null : inputTokenDetails.cachedTokens();
        }

        Long reasoningTokens() {
            return outputTokenDetails == null ? null : outputTokenDetails.reasoningTokens();
        }
    }

    record OpenAiInputTokenDetails(
            @JsonProperty("cached_tokens") Long cachedTokens
    ) {
    }

    record OpenAiOutputTokenDetails(
            @JsonProperty("reasoning_tokens") Long reasoningTokens
    ) {
    }
}
