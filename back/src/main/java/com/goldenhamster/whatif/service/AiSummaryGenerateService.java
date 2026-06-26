package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.exception.ai.AiReportPromptBuildException;
import com.goldenhamster.whatif.exception.simulation.SimulationStatsNotFoundException;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiSummaryGenerateService {

    private final AiSummaryStateService aiSummaryStateService;
    private final AiReportContextService aiReportContextService;
    private final AiReportPromptBuilder aiReportPromptBuilder;
    private final AiReportClient aiReportClient;

    public AiSummaryResponse generateSummary(Long userId, Long simulationId) {
        AiSummaryGenerationPreparation preparation = aiSummaryStateService.prepareGeneration(userId, simulationId);
        if (preparation.isCompleted()) {
            return preparation.completedResponse();
        }

        try {
            AiReportContext context = aiReportContextService.buildContext(simulationId);
            AiReportPrompt prompt = aiReportPromptBuilder.build(context);
            String summary = aiReportClient.generate(prompt);
            return aiSummaryStateService.completeGeneration(
                    preparation.aiSummaryId(),
                    summary,
                    LocalDateTime.now()
            );
        } catch (AiReportClientException | AiReportPromptBuildException | SimulationStatsNotFoundException exception) {
            log.warn(
                    "AI summary generation failed. simulationId={}, aiSummaryId={}",
                    simulationId,
                    preparation.aiSummaryId(),
                    exception
            );
            return aiSummaryStateService.failGeneration(preparation.aiSummaryId(), exception.getMessage());
        }
    }
}
