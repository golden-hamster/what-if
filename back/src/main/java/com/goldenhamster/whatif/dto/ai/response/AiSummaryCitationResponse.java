package com.goldenhamster.whatif.dto.ai.response;

import com.goldenhamster.whatif.entity.AiSummaryCitation;
import java.time.LocalDateTime;

public record AiSummaryCitationResponse(
        String fileId,
        String filename,
        String title,
        String publisher,
        String sourceUrl,
        String documentType,
        LocalDateTime publishedAt,
        String language
) {

    public static AiSummaryCitationResponse from(AiSummaryCitation citation) {
        return new AiSummaryCitationResponse(
                citation.getFileId(),
                citation.getFilename(),
                citation.getTitle(),
                citation.getPublisher(),
                citation.getSourceUrl(),
                citation.getDocumentType(),
                citation.getPublishedAt(),
                citation.getLanguage()
        );
    }
}
