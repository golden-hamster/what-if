package com.goldenhamster.whatif.client;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.goldenhamster.whatif.dto.ai.AiReportCitation;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    AiReportResult extractResult() {
        String summary = extractOutputText();
        if (output == null) {
            return AiReportResult.withoutCitations(summary);
        }

        Map<String, OpenAiSearchResult> searchResultsByFileId = output.stream()
                .filter(item -> item.results() != null)
                .flatMap(item -> item.results().stream())
                .filter(result -> StringUtils.hasText(result.fileId()))
                .collect(
                        LinkedHashMap::new,
                        (results, result) -> results.putIfAbsent(result.fileId(), result),
                        Map::putAll
                );

        Map<String, AiReportCitation> citationsByFileId = new LinkedHashMap<>();
        output.stream()
                .filter(item -> item.content() != null)
                .flatMap(item -> item.content().stream())
                .filter(content -> content.annotations() != null)
                .flatMap(content -> content.annotations().stream())
                .filter(annotation -> "file_citation".equals(annotation.type()))
                .filter(annotation -> StringUtils.hasText(annotation.fileId()))
                .forEach(annotation -> citationsByFileId.putIfAbsent(
                        annotation.fileId(),
                        toCitation(annotation, searchResultsByFileId.get(annotation.fileId()))
                ));

        return new AiReportResult(summary, List.copyOf(citationsByFileId.values()));
    }

    private AiReportCitation toCitation(OpenAiAnnotation annotation, OpenAiSearchResult searchResult) {
        Map<String, Object> attributes = searchResult == null || searchResult.attributes() == null
                ? Map.of()
                : searchResult.attributes();
        String filename = StringUtils.hasText(annotation.filename())
                ? annotation.filename()
                : searchResult == null ? null : searchResult.filename();
        return new AiReportCitation(
                annotation.fileId(),
                filename,
                stringAttribute(attributes, "title"),
                stringAttribute(attributes, "publisher"),
                stringAttribute(attributes, "source_url"),
                stringAttribute(attributes, "document_type"),
                longAttribute(attributes, "published_at"),
                stringAttribute(attributes, "language")
        );
    }

    private String stringAttribute(Map<String, Object> attributes, String key) {
        Object value = attributes.get(key);
        return value == null ? null : value.toString();
    }

    private Long longAttribute(Map<String, Object> attributes, String key) {
        Object value = attributes.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && StringUtils.hasText(text)) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    record OpenAiOutput(
            String type,
            @JsonAlias("search_results") List<OpenAiSearchResult> results,
            List<OpenAiContent> content
    ) {

        OpenAiOutput(List<OpenAiContent> content) {
            this(null, null, content);
        }
    }

    record OpenAiContent(
            String type,
            String text,
            List<OpenAiAnnotation> annotations
    ) {

        OpenAiContent(String type, String text) {
            this(type, text, null);
        }
    }

    record OpenAiAnnotation(
            String type,
            Integer index,
            @JsonProperty("file_id") String fileId,
            String filename
    ) {
    }

    record OpenAiSearchResult(
            @JsonProperty("file_id") String fileId,
            String filename,
            Double score,
            Map<String, Object> attributes,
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
