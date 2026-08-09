package com.goldenhamster.whatif.client;

import com.goldenhamster.whatif.config.OpenAiProperties;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
public class OpenAiSourceFileClient {

    private static final int MAX_CONTENT_BYTES = 1_000_000;

    private final RestClient openAiRestClient;
    private final OpenAiProperties properties;

    public String getContent(String fileId) {
        if (!StringUtils.hasText(properties.apiKey())) {
            throw new AiReportClientException("OpenAI API key가 설정되어 있지 않습니다.");
        }

        RestClientException originalFileException = null;
        try {
            String originalContent = getOriginalFileContent(fileId);
            if (StringUtils.hasText(originalContent)) {
                return originalContent;
            }
        } catch (RestClientException exception) {
            originalFileException = exception;
        }
        return getVectorStoreFileContent(fileId, originalFileException);
    }

    private String getOriginalFileContent(String fileId) {
        byte[] content = openAiRestClient.get()
                .uri("/v1/files/{fileId}/content", fileId)
                .accept(MediaType.TEXT_PLAIN, MediaType.APPLICATION_OCTET_STREAM)
                .retrieve()
                .body(byte[].class);
        if (content == null || content.length == 0) {
            return null;
        }
        validateContentSize(content.length);
        return new String(content, StandardCharsets.UTF_8);
    }

    private String getVectorStoreFileContent(String fileId, RestClientException originalFileException) {
        RestClientException lastException = originalFileException;
        for (String vectorStoreId : properties.vectorStoreIds()) {
            try {
                VectorStoreFileContentResponse response = openAiRestClient.get()
                        .uri(
                                "/v1/vector_stores/{vectorStoreId}/files/{fileId}/content",
                                vectorStoreId,
                                fileId
                        )
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(VectorStoreFileContentResponse.class);
                String content = joinTextContent(response);
                validateContentSize(content.getBytes(StandardCharsets.UTF_8).length);
                return content;
            } catch (RestClientException exception) {
                lastException = exception;
            }
        }
        throw new AiReportClientException("참고 자료 원문을 불러오지 못했습니다.", lastException);
    }

    private String joinTextContent(VectorStoreFileContentResponse response) {
        if (response == null) {
            throw new AiReportClientException("참고 자료의 내용이 비어 있습니다.");
        }

        String content = response.textItems().stream()
                .filter(item -> item != null && (item.type() == null || "text".equals(item.type())))
                .map(VectorStoreFileContent::text)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .reduce((left, right) -> left + "\n\n" + right)
                .orElseThrow(() -> new AiReportClientException("참고 자료의 내용이 비어 있습니다."));
        return content;
    }

    private void validateContentSize(int contentBytes) {
        if (contentBytes > MAX_CONTENT_BYTES) {
            throw new AiReportClientException("참고 자료가 표시 가능한 크기를 초과했습니다.");
        }
    }

    private record VectorStoreFileContentResponse(
            List<VectorStoreFileContent> content,
            List<VectorStoreFileContent> data
    ) {

        private List<VectorStoreFileContent> textItems() {
            if (content != null && !content.isEmpty()) {
                return content;
            }
            return Objects.requireNonNullElse(data, List.of());
        }
    }

    private record VectorStoreFileContent(String type, String text) {
    }
}
