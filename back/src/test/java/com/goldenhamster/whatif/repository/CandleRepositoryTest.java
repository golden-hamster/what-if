package com.goldenhamster.whatif.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@DataJpaTest
@Tag(TestTags.INTEGRATION)
class CandleRepositoryTest {

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Test
    void asset_symbol과_timeframe과_open_time_범위로_정렬_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(2), start.plusMinutes(2).plusSeconds(59),
                price("102"), price("103"), price("101"), price("102.5"), price("10"), price("1020")));
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));

        List<Candle> candles = candleRepository.findCandlesByOpenTimeBetween(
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
    void 기존_open_time들을_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));

        Set<LocalDateTime> existingOpenTimes = candleRepository.findExistingOpenTimes(
                asset,
                "1m",
                List.of(start, start.plusMinutes(1))
        );

        assertThat(existingOpenTimes).containsExactly(start);
    }

    @Test
    void timeframe의_최소_최대_open_time을_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));

        assertThat(candleRepository.findEarliestCandle("BTC", "1m"))
                .get()
                .extracting(Candle::getOpenTime)
                .isEqualTo(start);
        assertThat(candleRepository.findLatestCandle("BTC", "1m"))
                .get()
                .extracting(Candle::getOpenTime)
                .isEqualTo(start.plusMinutes(1));
    }

    @Test
    void 후보_시각_이후의_첫_candle을_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(10), start.plusMinutes(10).plusSeconds(59),
                price("110"), price("111"), price("109"), price("110.5"), price("10"), price("1100")));

        assertThat(candleRepository.findNextCandleFrom(
                "BTC",
                "1m",
                start.plusMinutes(5)
        ))
                .get()
                .extracting(Candle::getOpenTime)
                .isEqualTo(start.plusMinutes(10));
    }

    @Test
    void current_time_이전의_최근_candle을_내림차순으로_조회한다() {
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
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(4), start.plusMinutes(4).plusSeconds(59),
                price("104"), price("105"), price("103"), price("104.5"), price("10"), price("1040")));

        List<Candle> candles = candleRepository
                .findLatestCandlesBefore(
                        "BTC",
                        "1m",
                        start.plusMinutes(3),
                        PageRequest.of(0, 3)
                );

        assertThat(candles).hasSize(3);
        assertThat(candles).extracting(Candle::getOpenTime)
                .containsExactly(start.plusMinutes(2), start.plusMinutes(1), start);
    }

    @Test
    void open_time_cursor_이전의_candle_page를_중복_없이_조회한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        for (int i = 0; i < 6; i++) {
            LocalDateTime openTime = start.plusMinutes(i);
            candleRepository.save(Candle.create(
                    asset,
                    "1m",
                    openTime,
                    openTime.plusSeconds(59),
                    price(String.valueOf(100 + i)),
                    price(String.valueOf(101 + i)),
                    price(String.valueOf(99 + i)),
                    price(String.valueOf(100 + i)),
                    price("10"),
                    price("1000")
            ));
        }

        List<Candle> latestPage = candleRepository.findCandlePageBefore(
                "BTC",
                "1m",
                start,
                start.plusMinutes(6),
                PageRequest.of(0, 3)
        );
        List<Candle> previousPage = candleRepository.findCandlePageBefore(
                "BTC",
                "1m",
                start,
                latestPage.get(latestPage.size() - 1).getOpenTime(),
                PageRequest.of(0, 3)
        );

        assertThat(latestPage).extracting(Candle::getOpenTime)
                .containsExactly(start.plusMinutes(5), start.plusMinutes(4), start.plusMinutes(3));
        assertThat(previousPage).extracting(Candle::getOpenTime)
                .containsExactly(start.plusMinutes(2), start.plusMinutes(1), start);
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
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(3), start.plusMinutes(3).plusSeconds(59),
                price("103"), price("104"), price("102"), price("103.5"), price("10"), price("1030")));

        List<Candle> candles = candleRepository
                .findNextCandlesFrom(
                        "BTC",
                        "1m",
                        start,
                        PageRequest.of(0, 2)
                );

        assertThat(candles).hasSize(2);
        assertThat(candles).extracting(Candle::getOpenTime)
                .containsExactly(start, start.plusMinutes(1));
    }

    @Test
    void 공개_시간_범위의_candle_개수를_계산한다() {
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        candleRepository.save(Candle.create(asset, "1m", start, start.plusSeconds(59),
                price("100"), price("101"), price("99"), price("100.5"), price("10"), price("1000")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(1), start.plusMinutes(1).plusSeconds(59),
                price("101"), price("102"), price("100"), price("101.5"), price("10"), price("1010")));
        candleRepository.save(Candle.create(asset, "1m", start.plusMinutes(2), start.plusMinutes(2).plusSeconds(59),
                price("102"), price("103"), price("101"), price("102.5"), price("10"), price("1020")));

        long count = candleRepository.countCandlesBetween(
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
