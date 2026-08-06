package com.goldenhamster.whatif.dto.ai;

public record AiReportCitation(
        String fileId,
        String filename,
        String title,
        String publisher,
        String sourceUrl,
        String documentType,
        Long publishedAtEpoch,
        String language
) {
}
