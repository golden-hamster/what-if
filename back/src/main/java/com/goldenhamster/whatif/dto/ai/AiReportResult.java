package com.goldenhamster.whatif.dto.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record AiReportResult(
        String summary,
        List<AiReportCitation> citations
) {

    public AiReportResult {
        summary = Objects.requireNonNull(summary);
        Map<String, AiReportCitation> uniqueCitations = new LinkedHashMap<>();
        if (citations != null) {
            citations.stream()
                    .filter(Objects::nonNull)
                    .filter(citation -> citation.fileId() != null && !citation.fileId().isBlank())
                    .forEach(citation -> uniqueCitations.putIfAbsent(citation.fileId(), citation));
        }
        citations = List.copyOf(uniqueCitations.values());
    }

    public static AiReportResult withoutCitations(String summary) {
        return new AiReportResult(summary, List.of());
    }
}
