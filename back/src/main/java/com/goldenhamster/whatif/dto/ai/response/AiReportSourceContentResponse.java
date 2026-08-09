package com.goldenhamster.whatif.dto.ai.response;

public record AiReportSourceContentResponse(
        String fileId,
        String filename,
        String title,
        String content
) {
}
