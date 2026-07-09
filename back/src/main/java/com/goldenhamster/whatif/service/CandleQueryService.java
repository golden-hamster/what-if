package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.candle.CandleTimeRange;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.repository.CandleRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CandleQueryService {

    private final CandleRepository candleRepository;

    public List<Candle> findCandlesByOpenTimeBetween(
            String assetSymbol,
            String timeframe,
            LocalDateTime from,
            LocalDateTime to
    ) {
        return candleRepository.findCandlesByOpenTimeBetween(
                assetSymbol,
                timeframe,
                from,
                to
        );
    }

    public List<Candle> findCandlesBetween(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        return candleRepository.findCandlesBetween(
                assetSymbol,
                timeframe,
                startTime,
                endTime
        );
    }

    public List<Candle> findCandlesOverlapping(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        LocalDateTime openTimeFrom = startTime.minusMinutes(minutesOf(timeframe));
        return candleRepository.findCandlesOverlapping(
                assetSymbol,
                timeframe,
                openTimeFrom,
                startTime,
                endTime
        );
    }

    public List<Candle> findLatestCandlesBefore(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime,
            int limit
    ) {
        List<Candle> candles = candleRepository
                .findLatestCandlesBefore(
                        assetSymbol,
                        timeframe,
                        currentTime,
                        PageRequest.of(0, limit)
                );
        List<Candle> sortedCandles = new ArrayList<>(candles);
        Collections.reverse(sortedCandles);
        return sortedCandles;
    }

    public List<Candle> findNextCandlesFrom(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime,
            int limit
    ) {
        return candleRepository.findNextCandlesFrom(
                assetSymbol,
                timeframe,
                currentTime,
                PageRequest.of(0, limit)
        );
    }

    public Optional<Candle> findNextCandleFrom(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime
    ) {
        return candleRepository.findNextCandleFrom(
                assetSymbol,
                timeframe,
                currentTime
        );
    }

    public Optional<Candle> findLatestCandleBefore(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime
    ) {
        return candleRepository.findLatestCandleBefore(
                assetSymbol,
                timeframe,
                currentTime
        );
    }

    public long countCandlesBetween(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime currentTime
    ) {
        return candleRepository.countCandlesBetween(
                assetSymbol,
                timeframe,
                startTime,
                currentTime
        );
    }

    public Optional<CandleTimeRange> findTimeRange(String assetSymbol, String timeframe) {
        Optional<Candle> firstCandle = candleRepository.findEarliestCandle(
                assetSymbol,
                timeframe
        );
        Optional<Candle> lastCandle = candleRepository.findLatestCandle(
                assetSymbol,
                timeframe
        );

        if (firstCandle.isEmpty() || lastCandle.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(new CandleTimeRange(firstCandle.get().getOpenTime(), lastCandle.get().getOpenTime()));
    }

    private long minutesOf(String timeframe) {
        return switch (timeframe) {
            case "1m" -> 1L;
            case "5m" -> 5L;
            case "15m" -> 15L;
            case "30m" -> 30L;
            case "1h" -> 60L;
            case "6h" -> 360L;
            case "1d" -> 1_440L;
            default -> throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
        };
    }
}
