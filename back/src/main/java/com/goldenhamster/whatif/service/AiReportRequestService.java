package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.dto.ai.AiReportRequestStatus;
import com.goldenhamster.whatif.dto.ai.response.AiReportResponse;
import com.goldenhamster.whatif.dto.ai.response.AiReportRequestResponse;
import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.event.AiReportOutboxCreatedEvent;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiReportRequestService {

    private final SimulationRepository simulationRepository;
    private final AiReportRepository aiReportRepository;
    private final OutboxEventService outboxEventService;
    private final AiReportCapacityGate capacityGate;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public AiReportRequestResponse request(Long userId, Long simulationId) {
        Simulation simulation = simulationRepository.findByIdForUpdate(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
        validateOwner(userId, simulation);
        validateClosed(simulation);
        return request(userId, simulation);
    }

    public AiReportRequestResponse request(Long userId, Simulation simulation) {
        AiReport existingReport = aiReportRepository.findBySimulationId(simulation.getId()).orElse(null);
        if (existingReport != null && existingReport.isPending()) {
            return AiReportRequestResponse.of(
                    AiReportRequestStatus.ALREADY_PENDING,
                    AiReportResponse.from(existingReport)
            );
        }
        if (existingReport != null && existingReport.isCompleted()) {
            return AiReportRequestResponse.of(
                    AiReportRequestStatus.ALREADY_COMPLETED,
                    AiReportResponse.from(existingReport)
            );
        }

        AiReportCapacityGate.Reservation reservation = capacityGate.tryAcquire().orElse(null);
        if (reservation == null) {
            log.info(
                    "AI report request rejected by capacity gate",
                    kv("event", "ai_report_request_rejected_busy"),
                    kv("user_id", userId),
                    kv("simulation_id", simulation.getId())
            );
            return AiReportRequestResponse.rejectedBusy(
                    existingReport == null ? null : AiReportResponse.from(existingReport)
            );
        }

        try {
            AiReport report = prepareReport(simulation, existingReport);
            Long outboxEventId = existingReport == null
                    ? outboxEventService.createAiReportRequested(userId, simulation.getId())
                    : outboxEventService.restartAiReportRequested(userId, simulation.getId());
            eventPublisher.publishEvent(new AiReportOutboxCreatedEvent(outboxEventId, reservation));
            return AiReportRequestResponse.of(
                    AiReportRequestStatus.ACCEPTED,
                    AiReportResponse.from(report)
            );
        } catch (RuntimeException exception) {
            reservation.release();
            throw exception;
        }
    }

    private AiReport prepareReport(Simulation simulation, AiReport existingReport) {
        if (existingReport == null) {
            return aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        }
        existingReport.startGeneration();
        return existingReport;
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
