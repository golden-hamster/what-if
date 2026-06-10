package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.simulation.response.SimulationResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandlesResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.AccountNotFoundException;
import com.goldenhamster.whatif.exception.AssetNotFoundException;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.SimulationAlreadyExistsException;
import com.goldenhamster.whatif.exception.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.UserNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SimulationService {

    private static final String DEFAULT_ASSET_SYMBOL = "BTC";
    private static final String BASE_TIMEFRAME = "1m";
    private static final int MIN_CANDLE_LIMIT = 1;
    private static final int MAX_CANDLE_LIMIT = 500;

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final AssetRepository assetRepository;
    private final CandleRepository candleRepository;
    private final SimulationRepository simulationRepository;
    private final CandleQueryService candleQueryService;

    @Transactional
    public SimulationResponse getMySimulation(Long userId) {
        Simulation simulation = simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);

        return SimulationResponse.from(simulation);
    }

    public SimulationCandlesResponse getMySimulationCandles(Long userId, String timeframe, int limit) {
        validateCandleRequest(timeframe, limit);

        Simulation simulation = simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
        List<Candle> candles = candleQueryService.getRecentCompletedCandlesBefore(
                simulation.getAsset().getSymbol(),
                timeframe,
                simulation.getCurrentTime(),
                limit
        );
        if (candles.isEmpty()) {
            throw new CandleDataNotFoundException("시뮬레이션 캔들 데이터가 없습니다.");
        }

        return SimulationCandlesResponse.of(timeframe, candles);
    }

    @Transactional
    public SimulationResponse createSimulation(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);
        validateSimulationNotExists(userId);

        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(AccountNotFoundException::new);
        Asset asset = assetRepository.findBySymbol(DEFAULT_ASSET_SYMBOL)
                .orElseThrow(AssetNotFoundException::new);

        LocalDateTime startTime = selectRandomStartTime();
        BigDecimal initialAsset = account.getAvailableBalance();
        Simulation simulation = saveSimulation(user, asset, startTime, initialAsset);

        return SimulationResponse.from(simulation);
    }

    private void validateSimulationNotExists(Long userId) {
        if (simulationRepository.existsByUserId(userId)) {
            throw new SimulationAlreadyExistsException();
        }
    }

    private void validateCandleRequest(String timeframe, int limit) {
        if (!BASE_TIMEFRAME.equals(timeframe)) {
            throw new BadRequestException("지원하지 않는 timeframe입니다.");
        }
        if (limit < MIN_CANDLE_LIMIT || limit > MAX_CANDLE_LIMIT) {
            throw new BadRequestException("limit은 1 이상 500 이하로 요청해야 합니다.");
        }
    }

    private Simulation saveSimulation(User user, Asset asset, LocalDateTime startTime, BigDecimal initialAsset) {
        try {
            return simulationRepository.saveAndFlush(Simulation.create(user, asset, startTime, initialAsset));
        } catch (DataIntegrityViolationException exception) {
            throw new SimulationAlreadyExistsException();
        }
    }

    private LocalDateTime selectRandomStartTime() {
        Candle firstCandle = candleRepository
                .findFirstByAssetSymbolAndTimeframeOrderByOpenTimeAsc(DEFAULT_ASSET_SYMBOL, BASE_TIMEFRAME)
                .orElseThrow(() -> new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다."));
        Candle lastCandle = candleRepository
                .findFirstByAssetSymbolAndTimeframeOrderByOpenTimeDesc(DEFAULT_ASSET_SYMBOL, BASE_TIMEFRAME)
                .orElseThrow(() -> new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다."));

        LocalDateTime minimumStartTime = firstCandle.getOpenTime().plusMinutes(1);
        LocalDateTime maximumStartTime = lastCandle.getOpenTime();
        if (maximumStartTime.isBefore(minimumStartTime)) {
            return minimumStartTime;
        }

        LocalDateTime candidateTime = randomMinuteBetween(minimumStartTime, maximumStartTime);
        return candleRepository
                .findFirstByAssetSymbolAndTimeframeAndOpenTimeGreaterThanEqualOrderByOpenTimeAsc(
                        DEFAULT_ASSET_SYMBOL,
                        BASE_TIMEFRAME,
                        candidateTime
                )
                .orElseThrow(() -> new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다."))
                .getOpenTime();
    }

    private LocalDateTime randomMinuteBetween(LocalDateTime startTime, LocalDateTime endTime) {
        long minutes = ChronoUnit.MINUTES.between(startTime, endTime);
        if (minutes == 0) {
            return startTime;
        }

        long offset = ThreadLocalRandom.current().nextLong(minutes + 1);
        return startTime.plusMinutes(offset);
    }
}
