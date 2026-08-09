package com.goldenhamster.whatif.client;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.config.OpenAiProperties;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportContent;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
@RequiredArgsConstructor
@Slf4j
public class OpenAiReportClient implements AiReportClient {

    private static final String RESPONSES_PATH = "/v1/responses";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RestClient openAiRestClient;
    private final OpenAiProperties properties;

    @Override
    public AiReportResult generate(AiReportPrompt prompt) {
        validateConfiguration();

        try {
            long startedAt = System.nanoTime();
            OpenAiResponse response = openAiRestClient.post()
                    .uri(RESPONSES_PATH)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(buildRequest(prompt))
                    .retrieve()
                    .body(OpenAiResponse.class);
            long durationMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            if (response == null) {
                throw new AiReportClientException("OpenAI 응답이 비어 있습니다.");
            }
            String outputText = response.extractOutputText();
            AiReportContent content = parseContent(outputText);
            AiReportResult result = new AiReportResult(content, response.extractCitations());
            logCompletedResponse(prompt, response, outputText, durationMillis);
            return result;
        } catch (RestClientResponseException exception) {
            throw new AiReportClientException(buildResponseExceptionMessage(exception), exception);
        } catch (RestClientException exception) {
            throw new AiReportClientException(buildConnectionExceptionMessage(exception), exception);
        }
    }

    private AiReportContent parseContent(String outputText) {
        try {
            return OBJECT_MAPPER.readValue(outputText, AiReportContent.class);
        } catch (JsonProcessingException exception) {
            throw new AiReportClientException("OpenAI의 구조화 리포트 응답을 읽을 수 없습니다.", exception);
        }
    }

    private OpenAiRequest buildRequest(AiReportPrompt prompt) {
        if (properties.vectorStoreIds().isEmpty()) {
            return OpenAiRequest.of(
                    properties.model(),
                    prompt.instructions(),
                    prompt.input(),
                    properties.store()
            );
        }
        return OpenAiRequest.withFileSearch(
                properties.model(),
                prompt.instructions(),
                prompt.input(),
                properties.store(),
                properties.vectorStoreIds(),
                properties.fileSearchMaxResults(),
                prompt.retrievalContext()
        );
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

    private void logCompletedResponse(
            AiReportPrompt prompt,
            OpenAiResponse response,
            String outputText,
            long durationMillis
    ) {
        OpenAiResponse.OpenAiUsage usage = response.usage();
        String responseModel = StringUtils.hasText(response.model())
                ? response.model()
                : properties.model();
        int promptCharacters = prompt.instructions().length() + prompt.input().length();
        int promptBytes = prompt.instructions().getBytes(StandardCharsets.UTF_8).length
                + prompt.input().getBytes(StandardCharsets.UTF_8).length;

        log.info(
                "OpenAI response completed",
                kv("event", "openai_response_completed"),
                kv("openai_response_id", response.id()),
                kv("model", responseModel),
                kv("duration_ms", durationMillis),
                kv("prompt_chars", promptCharacters),
                kv("prompt_bytes", promptBytes),
                kv("input_tokens", usage == null ? null : usage.inputTokens()),
                kv("cached_tokens", usage == null ? null : usage.cachedTokens()),
                kv("output_tokens", usage == null ? null : usage.outputTokens()),
                kv("reasoning_tokens", usage == null ? null : usage.reasoningTokens()),
                kv("total_tokens", usage == null ? null : usage.totalTokens()),
                kv("response_chars", outputText.length())
        );
    }
}
