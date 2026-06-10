package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.exception.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SimulationTickService {

    private static final String BASE_TIMEFRAME = "1m";
    private static final int CANDLES_PER_TICK = 1;
    private static final long BASE_TIMEFRAME_MINUTES = 1L;

    private final SimulationRepository simulationRepository;
    private final CandleQueryService candleQueryService;

    public void validateSimulationExists(Long userId) {
        if (simulationRepository.findByUserId(userId).isEmpty()) {
            throw new SimulationNotFoundException();
        }
    }

    public SimulationStreamClockSnapshot getStreamClockSnapshot(Long userId) {
        Simulation simulation = getSimulationOrThrow(userId);
        return new SimulationStreamClockSnapshot(
                simulation.getCurrentTime(),
                findNextCandleAvailableTime(simulation)
        );
    }

    public Optional<LocalDateTime> findNextCandleAvailableTime(Long userId) {
        Simulation simulation = getSimulationOrThrow(userId);
        return findNextCandleAvailableTime(simulation);
    }

    public Optional<SimulationTickResult> prepareNextTick(Long userId) {
        Simulation simulation = getSimulationOrThrow(userId);
        String assetSymbol = simulation.getAsset().getSymbol();
        List<Candle> candles = candleQueryService.findNextCandlesFrom(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getCurrentTime(),
                CANDLES_PER_TICK
        );
        if (candles.isEmpty()) {
            return Optional.empty();
        }

        int firstSequence = calculateNextSequence(simulation, assetSymbol);
        Candle lastCandle = candles.get(candles.size() - 1);
        return Optional.of(new SimulationTickResult(
                BASE_TIMEFRAME,
                firstSequence,
                candles,
                calculateCandleAvailableTime(lastCandle)
        ));
    }

    @Transactional
    public void completeTick(Long userId, LocalDateTime checkpointTime) {
        Simulation simulation = getSimulationOrThrow(userId);
        simulation.changeCurrentTime(checkpointTime);
    }

    private Simulation getSimulationOrThrow(Long userId) {
        return simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
    }

    private Optional<LocalDateTime> findNextCandleAvailableTime(Simulation simulation) {
        return candleQueryService.findNextCandleFrom(
                simulation.getAsset().getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).map(this::calculateCandleAvailableTime);
    }

    private int calculateNextSequence(Simulation simulation, String assetSymbol) {
        long exposedCount = candleQueryService.countCompletedCandlesBetween(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getStartTime(),
                simulation.getCurrentTime()
        );
        return Math.toIntExact(exposedCount + 1);
    }

    private LocalDateTime calculateCandleAvailableTime(Candle candle) {
        return candle.getOpenTime().plusMinutes(BASE_TIMEFRAME_MINUTES);
    }
}
