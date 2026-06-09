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
                getNextCandleOpenTime(simulation)
        );
    }

    public Optional<LocalDateTime> getNextCandleOpenTime(Long userId) {
        Simulation simulation = getSimulation(userId);
        return getNextCandleOpenTime(simulation);
    }

    public Optional<SimulationTickResult> prepareNextTick(Long userId, int speed) {
        SimulationPlaybackSpeed.validate(speed);

        Simulation simulation = getSimulation(userId);
        String assetSymbol = simulation.getAsset().getSymbol();
        // tick 한 번은 다음 candle 하나만 공개하고, 배속은 stream loop의 진행 간격으로 처리한다.
        List<Candle> candles = candleQueryService.getNextCandlesAfter(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getCurrentTime(),
                CANDLES_PER_TICK
        );
        if (candles.isEmpty()) {
            return Optional.empty();
        }

        // sequence는 실제 과거 시각 대신 프론트에 내려주는 candle 번호다.
        int firstSequence = getNextSequence(simulation, assetSymbol);
        Candle lastCandle = candles.get(candles.size() - 1);
        return Optional.of(new SimulationTickResult(
                BASE_TIMEFRAME,
                speed,
                firstSequence,
                candles,
                lastCandle.getOpenTime()
        ));
    }

    @Transactional
    public void completeTick(Long userId, LocalDateTime lastOpenTime) {
        Simulation simulation = getSimulation(userId);
        // 이번 tick에서 마지막으로 공개한 candle 시각을 checkpoint로 기록한다.
        simulation.advanceTo(lastOpenTime);
    }

    private Simulation getSimulation(Long userId) {
        return simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
    }

    private Optional<LocalDateTime> getNextCandleOpenTime(Simulation simulation) {
        return candleQueryService.getNextCandleAfter(
                simulation.getAsset().getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).map(Candle::getOpenTime);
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
