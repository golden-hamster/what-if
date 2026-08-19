package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.dto.candle.CandleTimeRange;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class CandleQueryServiceIntegrationTest {

    @Autowired
    private CandleQueryService candleQueryService;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Test
    void asset_symbol과_timeframe과_기간으로_candle을_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));

        List<Candle> candles = candleQueryService.findCandlesByOpenTimeBetween(
                "BTC",
                "1m",
                start,
                start.plusMinutes(1)
        );

        assertThat(candles).hasSize(2);
        assertThat(candles).extracting(Candle::getOpenTime)
                .containsExactly(start, start.plusMinutes(1));
    }

    @Test
    void candle_시간_범위를_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));

        CandleTimeRange timeRange = candleQueryService.findTimeRange("BTC", "1m").orElseThrow();

        assertThat(timeRange.startTime()).isEqualTo(start);
        assertThat(timeRange.endTime()).isEqualTo(start.plusMinutes(1));
    }

    @Test
    void current_time_이전의_최근_candle을_오름차순으로_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(2), start.plusMinutes(2).plusSeconds(59),
                price("102"), price("103"), price("101"), price("102.5"), price("10"), price("1020")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(3), start.plusMinutes(3).plusSeconds(59),
                price("103"), price("104"), price("102"), price("103.5"), price("10"), price("1030")));

        List<Candle> candles = candleQueryService.findLatestCandlesBefore(
                "BTC",
                "1m",
                start.plusMinutes(3),
                3
        );

        assertThat(candles).hasSize(3);
        assertThat(candles).extracting(Candle::getOpenTime)
                .containsExactly(start, start.plusMinutes(1), start.plusMinutes(2));
    }

    @Test
    void current_time_이전의_최근_candle은_요청한_timeframe만_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "5m", start, start.plusMinutes(5).minusSeconds(1),
                price("200"), price("201"), price("199"), price("200.5"), price("10"), price("2000")));
        candleRepository.save(Candle.create(asset, "5m", start.plusMinutes(5), start.plusMinutes(10).minusSeconds(1),
                price("205"), price("206"), price("204"), price("205.5"), price("10"), price("2050")));
        candleRepository.save(Candle.create(asset, "5m", start.plusMinutes(10), start.plusMinutes(15).minusSeconds(1),
                price("210"), price("211"), price("209"), price("210.5"), price("10"), price("2100")));

        List<Candle> candles = candleQueryService.findLatestCandlesBefore(
                "BTC",
                "5m",
                start.plusMinutes(15),
                3
        );

        assertThat(candles).hasSize(3);
        assertThat(candles).extracting(Candle::getTimeframe)
                .containsOnly("5m");
        assertThat(candles).extracting(Candle::getOpenTime)
                .containsExactly(start, start.plusMinutes(5), start.plusMinutes(10));
    }

    @Test
    void current_time_이후의_candle을_오름차순으로_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(2), start.plusMinutes(2).plusSeconds(59),
                price("102"), price("103"), price("101"), price("102.5"), price("10"), price("1020")));

        List<Candle> candles = candleQueryService.findNextCandlesFrom(
                "BTC",
                "1m",
                start,
                2
        );

        assertThat(candles).hasSize(2);
        assertThat(candles).extracting(Candle::getOpenTime)
                .containsExactly(start, start.plusMinutes(1));
    }

    @Test
    void timeframe_길이만큼_open_time_하한을_보정해서_겹치는_candle을_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "5m", start.minusMinutes(5), start.minusSeconds(1),
                price("95"), price("96"), price("94"), price("95.5"), price("10"), price("950")));
        candleRepository.save(Candle.create(asset, "5m", start, start.plusMinutes(5).minusSeconds(1),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "5m", start.plusMinutes(5), start.plusMinutes(10).minusSeconds(1),
                price("105"), price("106"), price("104"), price("105.5"), price("10"), price("1050")));
        candleRepository.save(Candle.create(asset, "5m", start.plusMinutes(10), start.plusMinutes(15).minusSeconds(1),
                price("110"), price("111"), price("109"), price("110.5"), price("10"), price("1100")));

        List<Candle> candles = candleQueryService.findCandlesOverlapping(
                "BTC",
                "5m",
                start.plusMinutes(4),
                start.plusMinutes(10)
        );

        assertThat(candles).hasSize(2);
        assertThat(candles).extracting(Candle::getOpenTime)
                .containsExactly(start, start.plusMinutes(5));
    }

    @Test
    void 공개_시간_범위의_candle_개수를_계산한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));

        long count = candleQueryService.countCandlesBetween(
                "BTC",
                "1m",
                start,
                start.plusMinutes(2)
        );

        assertThat(count).isEqualTo(2);
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
