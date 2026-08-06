package com.goldenhamster.whatif.dto.ai.response;

import com.goldenhamster.whatif.entity.AiReportCitation;
import java.time.LocalDateTime;

public record AiReportCitationResponse(
        String fileId,
        String filename,
        String title,
        String publisher,
        String sourceUrl,
        boolean contentAvailable,
        String documentType,
        LocalDateTime publishedAt,
        String language
) {

    public static AiReportCitationResponse from(AiReportCitation citation) {
        return new AiReportCitationResponse(
                citation.getFileId(),
                citation.getFilename(),
                citation.getTitle(),
                citation.getPublisher(),
                citation.getPublicSourceUrl(),
                citation.isContentAvailable(),
                citation.getDocumentType(),
                citation.getPublishedAt(),
                citation.getLanguage()
        );
    }
}
