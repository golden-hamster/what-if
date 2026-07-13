package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import java.math.BigDecimal;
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

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime between :from and :to
            order by c.openTime asc
            """)
    List<Candle> findCandlesByOpenTimeBetween(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :startTime
              and c.openTime < :endTime
              and c.closeTime < :endTime
            order by c.openTime asc
            """)
    List<Candle> findCandlesBetween(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :openTimeFrom
              and c.openTime < :endTime
              and c.closeTime >= :startTime
              and c.closeTime < :endTime
            order by c.openTime asc
            """)
    List<Candle> findCandlesOverlapping(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("openTimeFrom") LocalDateTime openTimeFrom,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
            order by c.openTime asc
            limit 1
            """)
    Optional<Candle> findEarliestCandle(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
            order by c.openTime desc
            limit 1
            """)
    Optional<Candle> findLatestCandle(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :currentTime
            order by c.openTime asc
            limit 1
            """)
    Optional<Candle> findNextCandleFrom(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("currentTime") LocalDateTime currentTime
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime < :currentTime
              and c.closeTime < :currentTime
            order by c.openTime desc
            limit 1
            """)
    Optional<Candle> findLatestCandleBefore(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("currentTime") LocalDateTime currentTime
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime < :currentTime
              and c.closeTime < :currentTime
            order by c.openTime desc
            """)
    List<Candle> findLatestCandlesBefore(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("currentTime") LocalDateTime currentTime,
            Pageable pageable
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :lowerBound
              and c.openTime < :beforeTime
              and c.closeTime < :beforeTime
            order by c.openTime desc
            """)
    List<Candle> findCandlePageBefore(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("lowerBound") LocalDateTime lowerBound,
            @Param("beforeTime") LocalDateTime beforeTime,
            Pageable pageable
    );

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :currentTime
            order by c.openTime asc
            """)
    List<Candle> findNextCandlesFrom(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("currentTime") LocalDateTime currentTime,
            Pageable pageable
    );

    @Query("""
            select count(c)
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :startTime
              and c.openTime < :currentTime
              and c.closeTime < :currentTime
            """)
    long countCandlesBetween(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("startTime") LocalDateTime startTime,
            @Param("currentTime") LocalDateTime currentTime
    );

    @Query("""
            select c.closePrice
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :startTime
              and c.openTime < :endTime
              and c.closeTime < :endTime
            order by c.openTime asc
            limit 1
            """)
    Optional<BigDecimal> findFirstClosePriceBetween(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );

    @Query("""
            select c.closePrice
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.openTime >= :startTime
              and c.openTime < :endTime
              and c.closeTime < :endTime
            order by c.openTime desc
            limit 1
            """)
    Optional<BigDecimal> findLastClosePriceBetween(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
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
