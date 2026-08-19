package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.exception.ai.AiReportNotFoundException;
import com.goldenhamster.whatif.exception.ai.AiReportPromptBuildException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationStatsNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiReportGenerateService {

    private final AiReportStateService aiReportStateService;
    private final AiReportOutboxFinalizationService finalizationService;
    private final OutboxEventService outboxEventService;
    private final AiReportContextService aiReportContextService;
    private final AiReportPromptBuilder aiReportPromptBuilder;
    private final AiReportClient aiReportClient;

    public AiReportGenerationResult generateSummaryFromOutbox(
            Long outboxEventId,
            long fencingToken,
            Long userId,
            Long simulationId
    ) {
        AiReportGenerationPreparation preparation = prepareGeneration(
                outboxEventId,
                fencingToken,
                userId,
                simulationId
        );
        if (preparation.isDiscarded()) {
            log.info(
                    "Stale AI report generation attempt discarded before execution",
                    kv("event", "ai_report_stale_attempt_discarded"),
                    kv("outbox_event_id", outboxEventId),
                    kv("fencing_token", fencingToken),
                    kv("simulation_id", simulationId)
            );
            return AiReportGenerationResult.discarded();
        }
        if (preparation.isCompleted()) {
            log.info(
                    "AI report already completed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_report_id", preparation.aiReportId())
            );
            return finalizationService.completeExisting(
                    outboxEventId,
                    fencingToken,
                    preparation.completedResponse()
            );
        }

        AiReportResult reportResult;
        try {
            log.info(
                    "AI report generation started",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_report_id", preparation.aiReportId())
            );
            AiReportContext context = aiReportContextService.buildContext(simulationId);
            AiReportPrompt prompt = aiReportPromptBuilder.build(context);
            reportResult = aiReportClient.generate(prompt);
            reportResult.validateTradeNumbers(context.positions().size());
        } catch (AiReportClientException exception) {
            log.warn(
                    "AI report generation failed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_report_id", preparation.aiReportId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            return finalizationService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    preparation.aiReportId(),
                    exception.getMessage(),
                    isRetryable(exception)
            );
        } catch (AiReportPromptBuildException | SimulationStatsNotFoundException exception) {
            log.warn(
                    "AI report generation failed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_report_id", preparation.aiReportId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            return finalizationService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    preparation.aiReportId(),
                    exception.getMessage(),
                    false
            );
        } catch (RuntimeException exception) {
            log.error(
                    "AI report generation failed unexpectedly",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_report_id", preparation.aiReportId()),
                    kv("exception", exception.getClass().getSimpleName()),
                    exception
            );
            return finalizationService.failOrRetry(
                    outboxEventId,
                    fencingToken,
                    preparation.aiReportId(),
                    exception.getMessage(),
                    true
            );
        }

        AiReportGenerationResult result = finalizationService.complete(
                outboxEventId,
                fencingToken,
                preparation.aiReportId(),
                reportResult
        );
        if (!result.isDiscarded()) {
            log.info(
                    "AI report generation completed",
                    kv("user_id", userId),
                    kv("simulation_id", simulationId),
                    kv("ai_report_id", preparation.aiReportId()),
                    kv("fencing_token", fencingToken)
            );
        }
        return result;
    }

    private AiReportGenerationPreparation prepareGeneration(
            Long outboxEventId,
            long fencingToken,
            Long userId,
            Long simulationId
    ) {
        try {
            return aiReportStateService.prepareGeneration(
                    outboxEventId,
                    fencingToken,
                    userId,
                    simulationId
            );
        } catch (BadRequestException
                 | ForbiddenException
                 | SimulationNotFoundException
                 | AiReportNotFoundException exception) {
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
