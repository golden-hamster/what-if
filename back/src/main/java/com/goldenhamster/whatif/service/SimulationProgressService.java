package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.simulation.response.SimulationStreamResponse;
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
public class SimulationProgressService {

    private static final String BASE_TIMEFRAME = "1m";

    private final SimulationRepository simulationRepository;
    private final CandleQueryService candleQueryService;

    public void ensureSimulationExists(Long userId) {
        if (simulationRepository.findByUserId(userId).isEmpty()) {
            throw new SimulationNotFoundException();
        }
    }

    public Optional<SimulationStreamBatch> prepareNextBatch(Long userId, int speed) {
        SimulationPlaybackSpeed.validate(speed);

        Simulation simulation = simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
        String assetSymbol = simulation.getAsset().getSymbol();
        List<Candle> candles = candleQueryService.getNextCandlesAfter(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getCurrentTime(),
                speed
        );
        if (candles.isEmpty()) {
            return Optional.empty();
        }

        int firstSequence = getNextSequence(simulation, assetSymbol);
        Candle lastCandle = candles.get(candles.size() - 1);
        SimulationStreamResponse response = SimulationStreamResponse.of(
                BASE_TIMEFRAME,
                speed,
                firstSequence,
                candles
        );
        return Optional.of(new SimulationStreamBatch(response, lastCandle.getOpenTime()));
    }

    @Transactional
    public void updateCurrentTime(Long userId, LocalDateTime currentTime) {
        Simulation simulation = simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
        simulation.advanceTo(currentTime);
    }

    private int getNextSequence(Simulation simulation, String assetSymbol) {
        long exposedCount = candleQueryService.countCandlesBetween(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getStartTime(),
                simulation.getCurrentTime()
        );
        return Math.toIntExact(exposedCount + 1);
    }
}
