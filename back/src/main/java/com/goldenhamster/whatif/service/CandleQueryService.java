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

    public List<Candle> findCandlesBetween(String assetSymbol, String timeframe, LocalDateTime from, LocalDateTime to) {
        return candleRepository.findCandlesBetween(
                assetSymbol,
                timeframe,
                from,
                to
        );
    }

    public List<Candle> findCompletedCandlesBetween(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        return candleRepository.findCompletedCandlesBetween(
                assetSymbol,
                timeframe,
                startTime,
                endTime
        );
    }

    public List<Candle> findCompletedCandlesOverlapping(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        return candleRepository.findCompletedCandlesOverlapping(
                assetSymbol,
                timeframe,
                startTime,
                endTime
        );
    }

    public List<Candle> findRecentCompletedCandlesBefore(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime,
            int limit
    ) {
        List<Candle> candles = candleRepository
                .findRecentCompletedCandlesBefore(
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

    public Optional<Candle> findLatestCompletedCandleBefore(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime
    ) {
        return candleRepository.findLatestCompletedCandleBefore(
                assetSymbol,
                timeframe,
                currentTime
        );
    }

    public long countCompletedCandlesBetween(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime currentTime
    ) {
        return candleRepository.countCompletedCandlesBetween(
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
}
