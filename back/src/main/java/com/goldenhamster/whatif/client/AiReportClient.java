package com.goldenhamster.whatif.client;

import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportResult;

public interface AiReportClient {

    AiReportResult generate(AiReportPrompt prompt);
}
