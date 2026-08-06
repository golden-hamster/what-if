package com.goldenhamster.whatif.dto.ai;

public record AiReportPrompt(
        String instructions,
        String input,
        AiReportRetrievalContext retrievalContext
) {

    public AiReportPrompt(String instructions, String input) {
        this(instructions, input, null);
    }
}
