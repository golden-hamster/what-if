package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiReportResponse;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.exception.ai.AiReportNotFoundException;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AiReportStateService {

    private final SimulationRepository simulationRepository;
    private final AiReportRepository aiReportRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final PositionRepository positionRepository;

    @Transactional
    public AiReportGenerationPreparation prepareGeneration(
            Long outboxEventId,
            long fencingToken,
            Long userId,
            Long simulationId
    ) {
        OutboxEvent outboxEvent = outboxEventRepository.findByIdForUpdate(outboxEventId).orElse(null);
        if (outboxEvent == null || !outboxEvent.isOwnedBy(fencingToken)) {
            return AiReportGenerationPreparation.stale();
        }

        Simulation simulation = simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
        validateOwner(userId, simulation);
        validateClosed(simulation);

        return aiReportRepository.findBySimulationId(simulationId)
                .map(this::prepareExistingSummary)
                .orElseGet(() -> createPendingSummary(simulation));
    }

    @Transactional
    public AiReportResponse completeGeneration(
            Long aiReportId,
            AiReportResult result,
            LocalDateTime completedAt
    ) {
        AiReport aiReport = getAiReport(aiReportId);
        var positions = positionRepository.findPositionHistoryBySimulationId(
                aiReport.getSimulation().getId()
        );
        result.validateTradeNumbers(positions.size());
        Map<Integer, com.goldenhamster.whatif.entity.Position> positionsByTradeNumber =
                IntStream.range(0, positions.size())
                        .boxed()
                        .collect(Collectors.toMap(index -> index + 1, positions::get));
        aiReport.complete(result.content(), positionsByTradeNumber, completedAt);
        aiReport.clearCitations();
        result.citations().stream()
                .filter(citation -> citation.fileId() != null && !citation.fileId().isBlank())
                .forEach(citation -> aiReport.addCitation(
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
        return AiReportResponse.from(aiReport);
    }

    @Transactional
    public AiReportResponse failGeneration(Long aiReportId, String failureReason) {
        AiReport aiReport = getAiReport(aiReportId);
        aiReport.fail(failureReason);
        return AiReportResponse.from(aiReport);
    }

    @Transactional
    public AiReportResponse markPendingForRetry(Long aiReportId) {
        AiReport aiReport = getAiReport(aiReportId);
        aiReport.startGeneration();
        return AiReportResponse.from(aiReport);
    }

    private AiReportGenerationPreparation prepareExistingSummary(AiReport aiReport) {
        if (aiReport.isCompleted()) {
            return AiReportGenerationPreparation.completed(aiReport.getId(), AiReportResponse.from(aiReport));
        }

        aiReport.startGeneration();
        return AiReportGenerationPreparation.pending(aiReport.getId());
    }

    private AiReportGenerationPreparation createPendingSummary(Simulation simulation) {
        AiReport aiReport = aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        return AiReportGenerationPreparation.pending(aiReport.getId());
    }

    private AiReport getAiReport(Long aiReportId) {
        return aiReportRepository.findById(aiReportId)
                .orElseThrow(AiReportNotFoundException::new);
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
