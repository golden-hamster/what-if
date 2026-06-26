package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;
import com.goldenhamster.whatif.entity.AiSummary;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.exception.ai.AiSummaryNotFoundException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AiSummaryRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AiSummaryService {

    private final SimulationRepository simulationRepository;
    private final AiSummaryRepository aiSummaryRepository;

    public AiSummaryResponse getSummary(Long userId, Long simulationId) {
        Simulation simulation = simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
        validateOwner(userId, simulation);

        AiSummary aiSummary = aiSummaryRepository.findBySimulationId(simulationId)
                .orElseThrow(AiSummaryNotFoundException::new);
        return AiSummaryResponse.from(aiSummary);
    }

    private void validateOwner(Long userId, Simulation simulation) {
        if (!Objects.equals(simulation.getUser().getId(), userId)) {
            throw new ForbiddenException("시뮬레이션에 접근할 권한이 없습니다.");
        }
    }
}
