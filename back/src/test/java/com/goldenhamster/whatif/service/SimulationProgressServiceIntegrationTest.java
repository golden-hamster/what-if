package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.InvalidSimulationPlaybackSpeedException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
class SimulationProgressServiceIntegrationTest {

    @Autowired
    private SimulationProgressService simulationProgressService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Test
    void 배속만큼_current_time_이후의_candle을_준비한다() {
        User user = createUserWithAccount("progress-user-1");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        saveCandle(asset, start.plusMinutes(1), "101");
        saveCandle(asset, start.plusMinutes(2), "102");
        saveCandle(asset, start.plusMinutes(3), "103");
        saveCandle(asset, start.plusMinutes(4), "104");
        saveCandle(asset, start.plusMinutes(5), "105");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));

        Optional<SimulationStreamBatch> optionalBatch = simulationProgressService.prepareNextBatch(user.getId(), 5);

        assertThat(optionalBatch).isPresent();
        SimulationStreamBatch batch = optionalBatch.orElseThrow();
        assertThat(batch.response().timeframe()).isEqualTo("1m");
        assertThat(batch.response().speed()).isEqualTo(5);
        assertThat(batch.response().candles()).hasSize(5);
        assertThat(batch.response().candles()).extracting("sequence")
                .containsExactly(2, 3, 4, 5, 6);
        assertThat(batch.response().candles()).extracting("openPrice")
                .containsExactly(price("101"), price("102"), price("103"), price("104"), price("105"));
        assertThat(batch.lastOpenTime()).isEqualTo(start.plusMinutes(5));
        assertThat(simulation.getCurrentTime()).isEqualTo(start);
    }

    @Test
    void 전송_성공_후_current_time을_마지막_공개_candle로_갱신한다() {
        User user = createUserWithAccount("progress-user-2");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        saveCandle(asset, start.plusMinutes(1), "101");
        saveCandle(asset, start.plusMinutes(2), "102");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        SimulationStreamBatch batch = simulationProgressService.prepareNextBatch(user.getId(), 5).orElseThrow();

        simulationProgressService.updateCurrentTime(user.getId(), batch.lastOpenTime());

        assertThat(simulation.getCurrentTime()).isEqualTo(start.plusMinutes(2));
    }

    @Test
    void 다음_candle이_없으면_빈_결과를_반환한다() {
        User user = createUserWithAccount("progress-user-3");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));

        Optional<SimulationStreamBatch> optionalBatch = simulationProgressService.prepareNextBatch(user.getId(), 1);

        assertThat(optionalBatch).isEmpty();
    }

    @Test
    void 지원하지_않는_배속이면_예외가_발생한다() {
        User user = createUserWithAccount("progress-user-4");

        assertThatThrownBy(() -> simulationProgressService.prepareNextBatch(user.getId(), 2))
                .isInstanceOf(InvalidSimulationPlaybackSpeedException.class)
                .hasMessage("지원하지 않는 배속입니다.");
    }

    private User createUserWithAccount(String username) {
        User user = userRepository.save(User.create(username, "password", "이삭"));
        accountRepository.save(Account.createInitial(user, new BigDecimal("100000.00000000")));
        return user;
    }

    private void saveCandle(Asset asset, LocalDateTime openTime, String openPrice) {
        candleRepository.save(Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusSeconds(59),
                price(openPrice),
                price("101"),
                price("99"),
                price("100.5"),
                price("10"),
                price("1000")
        ));
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
