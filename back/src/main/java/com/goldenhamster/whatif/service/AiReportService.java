package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiReportResponse;
import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.AiReportCitation;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.exception.ai.AiReportNotFoundException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.NotFoundException;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AiReportService {

    private final SimulationRepository simulationRepository;
    private final AiReportRepository aiReportRepository;

    public AiReportResponse getReport(Long userId, Long simulationId) {
        return AiReportResponse.from(getAuthorizedReport(userId, simulationId));
    }

    public AiReportSourceTarget getSourceTarget(Long userId, Long simulationId, String fileId) {
        AiReport aiReport = getAuthorizedReport(userId, simulationId);
        AiReportCitation citation = aiReport.getCitations().stream()
                .filter(item -> item.getFileId().equals(fileId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("참고 자료를 찾을 수 없습니다."));
        if (!citation.isContentAvailable()) {
            throw new NotFoundException("제공할 수 있는 참고 자료가 아닙니다.");
        }
        return new AiReportSourceTarget(
                citation.getFileId(),
                citation.getFilename(),
                citation.getTitle()
        );
    }

    private AiReport getAuthorizedReport(Long userId, Long simulationId) {
        Simulation simulation = simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
        validateOwner(userId, simulation);

        AiReport aiReport = aiReportRepository.findBySimulationId(simulationId)
                .orElseThrow(AiReportNotFoundException::new);
        return aiReport;
    }

    private void validateOwner(Long userId, Simulation simulation) {
        if (!Objects.equals(simulation.getUser().getId(), userId)) {
            throw new ForbiddenException("시뮬레이션에 접근할 권한이 없습니다.");
        }
    }
}
