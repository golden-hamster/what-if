package com.goldenhamster.whatif.dto.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;

public record AiReportResult(
        AiReportContent content,
        List<AiReportCitation> citations
) {

    public AiReportResult {
        content = Objects.requireNonNull(content);
        Map<String, AiReportCitation> uniqueCitations = new LinkedHashMap<>();
        if (citations != null) {
            citations.stream()
                    .filter(Objects::nonNull)
                    .filter(citation -> citation.fileId() != null && !citation.fileId().isBlank())
                    .forEach(citation -> uniqueCitations.putIfAbsent(citation.fileId(), citation));
        }
        citations = List.copyOf(uniqueCitations.values());
    }

    public static AiReportResult withoutCitations(AiReportContent content) {
        return new AiReportResult(content, List.of());
    }

    public void validateTradeNumbers(int expectedTradeCount) {
        Set<Integer> actual = content.tradeEvaluations().stream()
                .map(AiTradeEvaluationContent::tradeNumber)
                .collect(Collectors.toSet());
        Set<Integer> expected = IntStream.rangeClosed(1, expectedTradeCount)
                .boxed()
                .collect(Collectors.toSet());
        if (content.tradeEvaluations().size() != expectedTradeCount || !actual.equals(expected)) {
            throw new AiReportClientException("OpenAI 응답의 거래별 평가가 입력 거래와 일치하지 않습니다.");
        }
    }
}
