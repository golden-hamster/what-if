package com.goldenhamster.whatif.client;

import com.goldenhamster.whatif.config.OpenAiProperties;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.exception.AiReportClientException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
public class OpenAiReportClient implements AiReportClient {

    private static final String RESPONSES_PATH = "/v1/responses";

    private final RestClient openAiRestClient;
    private final OpenAiProperties properties;

    @Override
    public String generate(AiReportPrompt prompt) {
        validateConfiguration();

        try {
            OpenAiResponse response = openAiRestClient.post()
                    .uri(RESPONSES_PATH)
                    .body(OpenAiRequest.of(properties.model(), prompt.instructions(), prompt.input()))
                    .retrieve()
                    .body(OpenAiResponse.class);
            if (response == null) {
                throw new AiReportClientException("OpenAI 응답이 비어 있습니다.");
            }
            return response.extractOutputText();
        } catch (RestClientException exception) {
            throw new AiReportClientException("OpenAI 리포트 생성 요청이 실패했습니다.", exception);
        }
    }

    private void validateConfiguration() {
        if (!StringUtils.hasText(properties.apiKey())) {
            throw new AiReportClientException("OpenAI API key가 설정되어 있지 않습니다.");
        }
        if (!StringUtils.hasText(properties.model())) {
            throw new AiReportClientException("OpenAI model이 설정되어 있지 않습니다.");
        }
    }
}
