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

    public List<Candle> getCandles(String assetSymbol, String timeframe, LocalDateTime from, LocalDateTime to) {
        return candleRepository.findByAssetSymbolAndTimeframeAndOpenTimeBetweenOrderByOpenTimeAsc(
                assetSymbol,
                timeframe,
                from,
                to
        );
    }

    public List<Candle> getRecentCompletedCandlesBefore(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime,
            int limit
    ) {
        List<Candle> candles = candleRepository
                .findByAssetSymbolAndTimeframeAndCloseTimeLessThanOrderByOpenTimeDesc(
                        assetSymbol,
                        timeframe,
                        currentTime,
                        PageRequest.of(0, limit)
                );
        List<Candle> sortedCandles = new ArrayList<>(candles);
        Collections.reverse(sortedCandles);
        return sortedCandles;
    }

    public List<Candle> getNextCandlesFrom(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime,
            int limit
    ) {
        return candleRepository.findByAssetSymbolAndTimeframeAndOpenTimeGreaterThanEqualOrderByOpenTimeAsc(
                assetSymbol,
                timeframe,
                currentTime,
                PageRequest.of(0, limit)
        );
    }

    public Optional<Candle> getNextCandleFrom(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime
    ) {
        return candleRepository.findFirstByAssetSymbolAndTimeframeAndOpenTimeGreaterThanEqualOrderByOpenTimeAsc(
                assetSymbol,
                timeframe,
                currentTime
        );
    }

    public Optional<Candle> getLatestCompletedCandleBefore(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime
    ) {
        return candleRepository.findFirstByAssetSymbolAndTimeframeAndCloseTimeLessThanOrderByCloseTimeDesc(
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
        return candleRepository.countByAssetSymbolAndTimeframeAndOpenTimeGreaterThanEqualAndCloseTimeLessThan(
                assetSymbol,
                timeframe,
                startTime,
                currentTime
        );
    }

    public Optional<CandleTimeRange> getTimeRange(String assetSymbol, String timeframe) {
        Optional<Candle> firstCandle = candleRepository.findFirstByAssetSymbolAndTimeframeOrderByOpenTimeAsc(
                assetSymbol,
                timeframe
        );
        Optional<Candle> lastCandle = candleRepository.findFirstByAssetSymbolAndTimeframeOrderByOpenTimeDesc(
                assetSymbol,
                timeframe
        );

        if (firstCandle.isEmpty() || lastCandle.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(new CandleTimeRange(firstCandle.get().getOpenTime(), lastCandle.get().getOpenTime()));
    }
}
