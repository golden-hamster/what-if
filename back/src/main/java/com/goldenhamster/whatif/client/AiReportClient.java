package com.goldenhamster.whatif.client;

import com.goldenhamster.whatif.dto.ai.AiReportPrompt;

public interface AiReportClient {

    String generate(AiReportPrompt prompt);
}
