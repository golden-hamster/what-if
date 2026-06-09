package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CandleRepository extends JpaRepository<Candle, Long> {

    List<Candle> findByAssetSymbolAndTimeframeAndOpenTimeBetweenOrderByOpenTimeAsc(
            String assetSymbol,
            String timeframe,
            LocalDateTime from,
            LocalDateTime to
    );

    Optional<Candle> findFirstByAssetSymbolAndTimeframeOrderByOpenTimeAsc(String assetSymbol, String timeframe);

    Optional<Candle> findFirstByAssetSymbolAndTimeframeOrderByOpenTimeDesc(String assetSymbol, String timeframe);

    Optional<Candle> findFirstByAssetSymbolAndTimeframeAndOpenTimeGreaterThanEqualOrderByOpenTimeAsc(
            String assetSymbol,
            String timeframe,
            LocalDateTime openTime
    );

    Optional<Candle> findFirstByAssetSymbolAndTimeframeAndOpenTimeGreaterThanOrderByOpenTimeAsc(
            String assetSymbol,
            String timeframe,
            LocalDateTime openTime
    );

    List<Candle> findByAssetSymbolAndTimeframeAndOpenTimeLessThanEqualOrderByOpenTimeDesc(
            String assetSymbol,
            String timeframe,
            LocalDateTime openTime,
            Pageable pageable
    );

    List<Candle> findByAssetSymbolAndTimeframeAndOpenTimeGreaterThanOrderByOpenTimeAsc(
            String assetSymbol,
            String timeframe,
            LocalDateTime openTime,
            Pageable pageable
    );

    long countByAssetSymbolAndTimeframeAndOpenTimeBetween(
            String assetSymbol,
            String timeframe,
            LocalDateTime startTime,
            LocalDateTime endTime
    );

    @Query("""
            select c.openTime
            from Candle c
            where c.asset = :asset
              and c.timeframe = :timeframe
              and c.openTime in :openTimes
            """)
    Set<LocalDateTime> findExistingOpenTimes(
            @Param("asset") Asset asset,
            @Param("timeframe") String timeframe,
            @Param("openTimes") Collection<LocalDateTime> openTimes
    );
}
