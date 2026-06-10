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

    public void ensureSimulationExists(Long userId) {
        if (simulationRepository.findByUserId(userId).isEmpty()) {
            throw new SimulationNotFoundException();
        }
    }

    public SimulationStreamClockSnapshot getStreamClockSnapshot(Long userId) {
        Simulation simulation = getSimulation(userId);
        return new SimulationStreamClockSnapshot(
                simulation.getCurrentTime(),
                getNextCandleAvailableTime(simulation)
        );
    }

    public Optional<LocalDateTime> getNextCandleAvailableTime(Long userId) {
        Simulation simulation = getSimulation(userId);
        return getNextCandleAvailableTime(simulation);
    }

    public Optional<SimulationTickResult> prepareNextTick(Long userId, int speed) {
        SimulationPlaybackSpeed.validate(speed);

        Simulation simulation = getSimulation(userId);
        String assetSymbol = simulation.getAsset().getSymbol();
        List<Candle> candles = candleQueryService.getNextCandlesFrom(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getCurrentTime(),
                CANDLES_PER_TICK
        );
        if (candles.isEmpty()) {
            return Optional.empty();
        }

        int firstSequence = getNextSequence(simulation, assetSymbol);
        Candle lastCandle = candles.get(candles.size() - 1);
        return Optional.of(new SimulationTickResult(
                BASE_TIMEFRAME,
                speed,
                firstSequence,
                candles,
                getCandleAvailableTime(lastCandle)
        ));
    }

    @Transactional
    public void completeTick(Long userId, LocalDateTime checkpointTime) {
        Simulation simulation = getSimulation(userId);
        simulation.advanceTo(checkpointTime);
    }

    private Simulation getSimulation(Long userId) {
        return simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
    }

    private Optional<LocalDateTime> getNextCandleAvailableTime(Simulation simulation) {
        return candleQueryService.getNextCandleFrom(
                simulation.getAsset().getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).map(this::getCandleAvailableTime);
    }

    private int getNextSequence(Simulation simulation, String assetSymbol) {
        long exposedCount = candleQueryService.countCompletedCandlesBetween(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getStartTime(),
                simulation.getCurrentTime()
        );
        return Math.toIntExact(exposedCount + 1);
    }

    private LocalDateTime getCandleAvailableTime(Candle candle) {
        return candle.getOpenTime().plusMinutes(BASE_TIMEFRAME_MINUTES);
    }
}
