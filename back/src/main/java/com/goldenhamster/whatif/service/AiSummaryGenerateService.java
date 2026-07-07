package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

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
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiSummaryGenerateService {

    private final AiSummaryStateService aiSummaryStateService;
    private final AiReportContextService aiReportContextService;
    private final AiReportPromptBuilder aiReportPromptBuilder;
    private final AiReportClient aiReportClient;

    public AiSummaryResponse generateSummary(Long userId, Long simulationId) {
        return generateSummary(userId, simulationId, false).response();
    }

    public AiSummaryGenerationResult generateSummaryFromOutbox(
            Long userId,
            Long simulationId,
            boolean restartPending
    ) {
        return generateSummary(userId, simulationId, restartPending);
    }

    private AiSummaryGenerationResult generateSummary(Long userId, Long simulationId, boolean restartPending) {
        AiSummaryGenerationPreparation preparation = aiSummaryStateService.prepareGeneration(
                userId,
                simulationId,
                restartPending
        );
        if (preparation.isCompleted()) {
            log.info(
                    "AI summary already completed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId())
            );
            return AiSummaryGenerationResult.completed(preparation.completedResponse());
        }

        try {
            log.info(
                    "AI summary generation started",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId())
            );
            AiReportContext context = aiReportContextService.buildContext(simulationId);
            AiReportPrompt prompt = aiReportPromptBuilder.build(context);
            String summary = aiReportClient.generate(prompt);
            AiSummaryResponse response = aiSummaryStateService.completeGeneration(
                    preparation.aiSummaryId(),
                    summary,
                    LocalDateTime.now()
            );
            log.info(
                    "AI summary generation completed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId())
            );
            return AiSummaryGenerationResult.completed(response);
        } catch (AiReportClientException exception) {
            log.warn(
                    "AI summary generation failed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            AiSummaryResponse response = aiSummaryStateService.failGeneration(
                    preparation.aiSummaryId(),
                    exception.getMessage()
            );
            return AiSummaryGenerationResult.failure(response, isRetryable(exception));
        } catch (AiReportPromptBuildException | SimulationStatsNotFoundException exception) {
            log.warn(
                    "AI summary generation failed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            AiSummaryResponse response = aiSummaryStateService.failGeneration(
                    preparation.aiSummaryId(),
                    exception.getMessage()
            );
            return AiSummaryGenerationResult.failure(response, false);
        }
    }

    private boolean isRetryable(AiReportClientException exception) {
        if (exception.getCause() instanceof RestClientResponseException responseException) {
            int statusCode = responseException.getStatusCode().value();
            return statusCode == 429 || responseException.getStatusCode().is5xxServerError();
        }
        return true;
    }
}
