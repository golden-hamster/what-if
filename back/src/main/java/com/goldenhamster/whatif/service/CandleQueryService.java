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

    public List<Candle> getRecentCandlesUntil(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime,
            int limit
    ) {
        List<Candle> candles = candleRepository
                .findByAssetSymbolAndTimeframeAndOpenTimeLessThanEqualOrderByOpenTimeDesc(
                        assetSymbol,
                        timeframe,
                        currentTime,
                        PageRequest.of(0, limit)
                );
        List<Candle> sortedCandles = new ArrayList<>(candles);
        Collections.reverse(sortedCandles);
        return sortedCandles;
    }

    public List<Candle> getNextCandlesAfter(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime,
            int limit
    ) {
        return candleRepository.findByAssetSymbolAndTimeframeAndOpenTimeGreaterThanOrderByOpenTimeAsc(
                assetSymbol,
                timeframe,
                currentTime,
                PageRequest.of(0, limit)
        );
    }

    public Optional<Candle> getNextCandleAfter(
            String assetSymbol,
            String timeframe,
            LocalDateTime currentTime
    ) {
        return candleRepository.findFirstByAssetSymbolAndTimeframeAndOpenTimeGreaterThanOrderByOpenTimeAsc(
                assetSymbol,
                timeframe,
                currentTime
        );
    }

    public long countCandlesBetween(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime endTime
    ) {
        return candleRepository.countByAssetSymbolAndTimeframeAndOpenTimeBetween(
                assetSymbol,
                timeframe,
                startTime,
                endTime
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
