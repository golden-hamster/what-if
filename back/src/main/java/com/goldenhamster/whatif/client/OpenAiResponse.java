package com.goldenhamster.whatif.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import java.util.List;
import org.springframework.util.StringUtils;

record OpenAiResponse(
        @JsonProperty("output_text") String outputText,
        List<OpenAiOutput> output
) {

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
}
