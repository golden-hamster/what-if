package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.candle.CandleTimeRange;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.repository.CandleRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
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
