package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.entity.AiSummary;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.exception.ai.AiSummaryNotFoundException;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AiSummaryRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AiSummaryStateService {

    private final SimulationRepository simulationRepository;
    private final AiSummaryRepository aiSummaryRepository;
    private final OutboxEventRepository outboxEventRepository;

    @Transactional
    public AiSummaryGenerationPreparation prepareGeneration(
            Long outboxEventId,
            long fencingToken,
            Long userId,
            Long simulationId
    ) {
        OutboxEvent outboxEvent = outboxEventRepository.findByIdForUpdate(outboxEventId).orElse(null);
        if (outboxEvent == null || !outboxEvent.isOwnedBy(fencingToken)) {
            return AiSummaryGenerationPreparation.stale();
        }

        Simulation simulation = simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
        validateOwner(userId, simulation);
        validateClosed(simulation);

        return aiSummaryRepository.findBySimulationId(simulationId)
                .map(this::prepareExistingSummary)
                .orElseGet(() -> createPendingSummary(simulation));
    }

    @Transactional
    public AiSummaryResponse completeGeneration(Long aiSummaryId, String summary, LocalDateTime completedAt) {
        return completeGeneration(aiSummaryId, AiReportResult.withoutCitations(summary), completedAt);
    }

    @Transactional
    public AiSummaryResponse completeGeneration(
            Long aiSummaryId,
            AiReportResult result,
            LocalDateTime completedAt
    ) {
        AiSummary aiSummary = getAiSummary(aiSummaryId);
        aiSummary.complete(result.summary(), completedAt);
        aiSummary.clearCitations();
        result.citations().stream()
                .filter(citation -> citation.fileId() != null && !citation.fileId().isBlank())
                .forEach(citation -> aiSummary.addCitation(
                        citation.fileId(),
                        citation.filename(),
                        citation.title(),
                        citation.publisher(),
                        citation.sourceUrl(),
                        citation.documentType(),
                        citation.publishedAtEpoch() == null
                                ? null
                                : LocalDateTime.ofEpochSecond(
                                        citation.publishedAtEpoch(),
                                        0,
                                        ZoneOffset.UTC
                                ),
                        citation.language()
                ));
        return AiSummaryResponse.from(aiSummary);
    }

    @Transactional
    public AiSummaryResponse failGeneration(Long aiSummaryId, String failureReason) {
        AiSummary aiSummary = getAiSummary(aiSummaryId);
        aiSummary.fail(failureReason);
        return AiSummaryResponse.from(aiSummary);
    }

    @Transactional
    public AiSummaryResponse markPendingForRetry(Long aiSummaryId) {
        AiSummary aiSummary = getAiSummary(aiSummaryId);
        aiSummary.startGeneration();
        return AiSummaryResponse.from(aiSummary);
    }

    private AiSummaryGenerationPreparation prepareExistingSummary(AiSummary aiSummary) {
        if (aiSummary.isCompleted()) {
            return AiSummaryGenerationPreparation.completed(aiSummary.getId(), AiSummaryResponse.from(aiSummary));
        }

        aiSummary.startGeneration();
        return AiSummaryGenerationPreparation.pending(aiSummary.getId());
    }

    private AiSummaryGenerationPreparation createPendingSummary(Simulation simulation) {
        AiSummary aiSummary = aiSummaryRepository.saveAndFlush(AiSummary.pending(simulation));
        return AiSummaryGenerationPreparation.pending(aiSummary.getId());
    }

    private AiSummary getAiSummary(Long aiSummaryId) {
        return aiSummaryRepository.findById(aiSummaryId)
                .orElseThrow(AiSummaryNotFoundException::new);
    }

    private void validateOwner(Long userId, Simulation simulation) {
        if (!Objects.equals(simulation.getUser().getId(), userId)) {
            throw new ForbiddenException("시뮬레이션에 접근할 권한이 없습니다.");
        }
    }

    private void validateClosed(Simulation simulation) {
        if (simulation.getStatus() != SimulationStatus.CLOSED) {
            throw new BadRequestException("종료된 시뮬레이션만 AI 리포트를 생성할 수 있습니다.");
        }
    }
}
