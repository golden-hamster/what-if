package com.goldenhamster.whatif.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.config.OpenAiProperties;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
@RequiredArgsConstructor
public class OpenAiReportClient implements AiReportClient {

    private static final String RESPONSES_PATH = "/v1/responses";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RestClient openAiRestClient;
    private final OpenAiProperties properties;

    @Override
    public String generate(AiReportPrompt prompt) {
        validateConfiguration();

        try {
            OpenAiResponse response = openAiRestClient.post()
                    .uri(RESPONSES_PATH)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(OpenAiRequest.of(
                            properties.model(),
                            prompt.instructions(),
                            prompt.input(),
                            properties.store()
                    ))
                    .retrieve()
                    .body(OpenAiResponse.class);
            if (response == null) {
                throw new AiReportClientException("OpenAI 응답이 비어 있습니다.");
            }
            return response.extractOutputText();
        } catch (RestClientResponseException exception) {
            throw new AiReportClientException(buildResponseExceptionMessage(exception), exception);
        } catch (RestClientException exception) {
            throw new AiReportClientException(buildConnectionExceptionMessage(exception), exception);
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

    private String buildResponseExceptionMessage(RestClientResponseException exception) {
        String status = exception.getStatusCode().value()
                + (StringUtils.hasText(exception.getStatusText()) ? " " + exception.getStatusText() : "");
        String openAiErrorMessage = extractOpenAiErrorMessage(exception.getResponseBodyAsString());

        if (StringUtils.hasText(openAiErrorMessage)) {
            return "OpenAI 요청이 실패했습니다. (%s) %s".formatted(status, openAiErrorMessage);
        }
        return "OpenAI 요청이 실패했습니다. (%s)".formatted(status);
    }

    private String extractOpenAiErrorMessage(String responseBody) {
        if (!StringUtils.hasText(responseBody)) {
            return null;
        }

        try {
            return OBJECT_MAPPER.readValue(responseBody, OpenAiErrorResponse.class)
                    .extractMessage();
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    private String buildConnectionExceptionMessage(RestClientException exception) {
        Throwable cause = exception.getMostSpecificCause();
        if (cause != null && StringUtils.hasText(cause.getMessage())) {
            return "OpenAI 연결에 실패했습니다. " + cause.getMessage();
        }
        if (StringUtils.hasText(exception.getMessage())) {
            return "OpenAI 연결에 실패했습니다. " + exception.getMessage();
        }
        return "OpenAI 연결에 실패했습니다.";
    }
}
