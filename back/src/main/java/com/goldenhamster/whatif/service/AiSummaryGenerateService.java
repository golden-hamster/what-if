package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.exception.ai.AiReportPromptBuildException;
import com.goldenhamster.whatif.exception.ai.AiSummaryGenerationInProgressException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationStatsNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiSummaryGenerateService {

    private final AiSummaryStateService aiSummaryStateService;
    private final AiSummaryOutboxFinalizationService finalizationService;
    private final OutboxEventService outboxEventService;
    private final AiReportContextService aiReportContextService;
    private final AiReportPromptBuilder aiReportPromptBuilder;
    private final AiReportClient aiReportClient;

    public AiSummaryGenerationResult generateSummaryFromOutbox(
            Long outboxEventId,
            long fencingToken,
            Long userId,
            Long simulationId,
            boolean restartPending
    ) {
        AiSummaryGenerationPreparation preparation = prepareGeneration(
                outboxEventId,
                fencingToken,
                userId,
                simulationId,
                restartPending
        );
        if (preparation.isDiscarded()) {
            log.info(
                    "Stale AI summary generation attempt discarded before execution",
                    kv("event", "ai_summary_stale_attempt_discarded"),
                    kv("outbox_event_id", outboxEventId),
                    kv("fencing_token", fencingToken),
                    kv("simulation_id", simulationId)
            );
            return AiSummaryGenerationResult.discarded();
        }
        if (preparation.isCompleted()) {
            log.info(
                    "AI summary already completed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId())
            );
            return finalizationService.completeExisting(
                    outboxEventId,
                    fencingToken,
                    preparation.completedResponse()
            );
        }

        String summary;
        try {
            log.info(
                    "AI summary generation started",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId())
            );
            AiReportContext context = aiReportContextService.buildContext(simulationId);
            AiReportPrompt prompt = aiReportPromptBuilder.build(context);
            summary = aiReportClient.generate(prompt);
        } catch (AiReportClientException exception) {
            log.warn(
                    "AI summary generation failed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            return finalizationService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    preparation.aiSummaryId(),
                    exception.getMessage(),
                    isRetryable(exception)
            );
        } catch (AiReportPromptBuildException | SimulationStatsNotFoundException exception) {
            log.warn(
                    "AI summary generation failed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            return finalizationService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    preparation.aiSummaryId(),
                    exception.getMessage(),
                    false
            );
        } catch (RuntimeException exception) {
            log.error(
                    "AI summary generation failed unexpectedly",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            return finalizationService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    preparation.aiSummaryId(),
                    exception.getMessage(),
                    true
            );
        }

        AiSummaryGenerationResult result = finalizationService.complete(
                outboxEventId,
                fencingToken,
                preparation.aiSummaryId(),
                summary
        );
        if (!result.isDiscarded()) {
            log.info(
                    "AI summary generation completed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_summary_id", preparation.aiSummaryId()),
                    kv("fencing_token", fencingToken)
            );
        }
        return result;
    }

    private AiSummaryGenerationPreparation prepareGeneration(
            Long outboxEventId,
            long fencingToken,
            Long userId,
            Long simulationId,
            boolean restartPending
    ) {
        try {
            return aiSummaryStateService.prepareGeneration(
                    outboxEventId,
                    fencingToken,
                    userId,
                    simulationId,
                    restartPending
            );
        } catch (AiSummaryGenerationInProgressException exception) {
            throw exception;
        } catch (BadRequestException | ForbiddenException | SimulationNotFoundException exception) {
            outboxEventService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    exception.getMessage(),
                    false
            );
            throw exception;
        } catch (RuntimeException exception) {
            outboxEventService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    exception.getMessage(),
                    true
            );
            throw exception;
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
