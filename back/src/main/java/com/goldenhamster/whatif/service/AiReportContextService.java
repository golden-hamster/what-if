package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportExecutionContext;
import com.goldenhamster.whatif.dto.ai.AiReportMarketContext;
import com.goldenhamster.whatif.dto.ai.AiReportPositionContext;
import com.goldenhamster.whatif.dto.ai.AiReportSimulationContext;
import com.goldenhamster.whatif.dto.ai.AiReportStatsContext;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationStatsNotFoundException;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.PositionExecutionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AiReportContextService {

    private static final List<TimeframeWindow> TIMEFRAME_WINDOWS = List.of(
            new TimeframeWindow("1m", 30),
            new TimeframeWindow("5m", 24),
            new TimeframeWindow("15m", 16),
            new TimeframeWindow("30m", 12),
            new TimeframeWindow("1h", 12),
            new TimeframeWindow("6h", 8),
            new TimeframeWindow("1d", 8)
    );

    private final SimulationRepository simulationRepository;
    private final SimulationStatsRepository simulationStatsRepository;
    private final PositionRepository positionRepository;
    private final PositionExecutionRepository positionExecutionRepository;
    private final CandleQueryService candleQueryService;

    public AiReportContext buildContext(Long simulationId) {
        Simulation simulation = simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
        validateClosed(simulation);

        SimulationStats stats = simulationStatsRepository.findBySimulationId(simulationId)
                .orElseThrow(SimulationStatsNotFoundException::new);
        List<Position> positions = positionRepository.findPositionHistoryBySimulationId(simulationId);
        Map<Long, List<AiReportExecutionContext>> executionsByPositionId =
                findExecutionsByPositionId(positions);

        return new AiReportContext(
                AiReportSimulationContext.from(simulation),
                AiReportStatsContext.from(stats),
                IntStream.range(0, positions.size())
                        .mapToObj(index -> AiReportPositionContext.of(
                                index + 1,
                                positions.get(index),
                                executionsByPositionId.getOrDefault(
                                        positions.get(index).getId(),
                                        List.of()
                                ),
                                buildMarketContexts(
                                        simulation.getAsset().getSymbol(),
                                        positions.get(index)
                                )
                        ))
                        .toList()
        );
    }

    private Map<Long, List<AiReportExecutionContext>> findExecutionsByPositionId(
            List<Position> positions
    ) {
        if (positions.isEmpty()) {
            return Map.of();
        }

        List<Long> positionIds = positions.stream()
                .map(Position::getId)
                .toList();
        return positionExecutionRepository.findAllByPositionIds(positionIds)
                .stream()
                .collect(Collectors.groupingBy(
                        execution -> execution.getPosition().getId(),
                        Collectors.mapping(AiReportExecutionContext::from, Collectors.toList())
                ));
    }

    private void validateClosed(Simulation simulation) {
        if (simulation.getStatus() != SimulationStatus.CLOSED) {
            throw new BadRequestException("종료된 시뮬레이션만 AI 리포트 context를 생성할 수 있습니다.");
        }
    }

    private List<AiReportMarketContext> buildMarketContexts(String assetSymbol, Position position) {
        return TIMEFRAME_WINDOWS.stream()
                .map(timeframeWindow -> AiReportMarketContext.of(
                        timeframeWindow.timeframe(),
                        findRecentCandles(assetSymbol, position, timeframeWindow)
                ))
                .toList();
    }

    private List<Candle> findRecentCandles(
            String assetSymbol,
            Position position,
            TimeframeWindow timeframeWindow
    ) {
        return candleQueryService.findLatestCandlesBefore(
                assetSymbol,
                timeframeWindow.timeframe(),
                position.getOpenedAt(),
                timeframeWindow.limit()
        );
    }

    private record TimeframeWindow(String timeframe, int limit) {
    }
}
