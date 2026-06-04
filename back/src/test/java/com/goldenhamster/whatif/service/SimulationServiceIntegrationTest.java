package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.simulation.response.SimulationCreateResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.AssetNotFoundException;
import com.goldenhamster.whatif.exception.CandleDataNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
class SimulationServiceIntegrationTest {

    @Autowired
    private SimulationService simulationService;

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
    void BTC_1분봉_범위에서_simulation을_생성한다() {
        User user = createUserWithAccount("user1");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        saveCandle(asset, start.plusMinutes(10));

        SimulationCreateResponse response = simulationService.createSimulation(user.getId());

        Simulation simulation = simulationRepository.findById(response.simulationId()).orElseThrow();
        assertThat(simulation.getUser().getId()).isEqualTo(user.getId());
        assertThat(simulation.getAsset().getSymbol()).isEqualTo("BTC");
        assertThat(simulation.getStartTime()).isBetween(start, start.plusMinutes(10));
        assertThat(simulation.getCurrentTime()).isEqualTo(simulation.getStartTime());
        assertThat(simulation.getSpeed()).isEqualTo(1);
        assertThat(simulation.getStatus()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(simulation.getInitialAsset()).isEqualByComparingTo("100000.00000000");
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.speed()).isEqualTo(1);
        assertThat(response.status()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(response.initialAsset()).isEqualByComparingTo("100000.00000000");
    }

    @Test
    void BTC_asset이_없으면_simulation을_생성하지_않는다() {
        User user = createUserWithAccount("user2");

        assertThatThrownBy(() -> simulationService.createSimulation(user.getId()))
                .isInstanceOf(AssetNotFoundException.class)
                .hasMessage("자산을 찾을 수 없습니다.");
    }

    @Test
    void BTC_1분봉_candle이_없으면_simulation을_생성하지_않는다() {
        User user = createUserWithAccount("user3");
        assetRepository.save(Asset.create("BTC", "Bitcoin"));

        assertThatThrownBy(() -> simulationService.createSimulation(user.getId()))
                .isInstanceOf(CandleDataNotFoundException.class)
                .hasMessage("BTC 1m 캔들 데이터가 없습니다.");
    }

    private User createUserWithAccount(String username) {
        User user = userRepository.save(User.create(username, "password", "이삭"));
        accountRepository.save(Account.createInitial(user, new BigDecimal("100000.00000000")));
        return user;
    }

    private void saveCandle(Asset asset, LocalDateTime openTime) {
        candleRepository.save(Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusSeconds(59),
                price("100"),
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
