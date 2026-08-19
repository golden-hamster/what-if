package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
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
class SimulationStatsServiceIntegrationTest {

    @Autowired
    private SimulationService simulationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Autowired
    private SimulationStatsRepository simulationStatsRepository;

    @Test
    void simulation_종료시_포지션과_캔들_기준으로_통계를_생성한다() {
        User user = createUserWithAccount("stats-user");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime end = start.plusMinutes(11);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));
        simulation.changeCurrentTime(end);
        saveCandle(asset, start, "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "120.00000000");
        saveCandle(asset, start.plusMinutes(2), "90.00000000");
        saveCandle(asset, start.plusMinutes(3), "150.00000000");
        saveClosedPosition(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                10,
                "100.00000000",
                "10.00000000",
                "100.00000000",
                "110.00000000",
                start,
                start.plusMinutes(5)
        );
        saveClosedPosition(
                user,
                asset,
                simulation,
                PositionSide.SHORT,
                5,
                "100.00000000",
                "10.00000000",
                "200.00000000",
                "110.00000000",
                start,
                start.plusMinutes(10)
        );
        saveLiquidatedPosition(
                user,
                asset,
                simulation,
                20,
                "100.00000000",
                "10.00000000",
                "1000.00000000",
                start,
                start.plusMinutes(2)
        );

        simulationService.finishSimulationByUserId(user.getId());

        SimulationStats stats = simulationStatsRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(stats.getTradeCount()).isEqualTo(3);
        assertThat(stats.getWinCount()).isEqualTo(1);
        assertThat(stats.getLoseCount()).isEqualTo(2);
        assertThat(stats.getLongCount()).isEqualTo(2);
        assertThat(stats.getShortCount()).isEqualTo(1);
        assertThat(stats.getLiquidationCount()).isEqualTo(1);
        assertThat(stats.getMaxLeverage()).isEqualTo(20);
        assertThat(stats.getAvgLeverage()).isEqualByComparingTo("11.6667");
        assertThat(stats.getMarketReturn()).isEqualByComparingTo("50.0000");
        assertThat(stats.getAvgProfitRate()).isEqualByComparingTo("-16.6667");
        assertThat(stats.getMaxProfitRate()).isEqualByComparingTo("100.0000");
        assertThat(stats.getMaxProfitAmount()).isEqualByComparingTo("100.00000000");
        assertThat(stats.getMaxLossRate()).isEqualByComparingTo("-100.0000");
        assertThat(stats.getMaxLossAmount()).isEqualByComparingTo("-1000.00000000");
        assertThat(stats.getAvgHoldingSeconds()).isEqualTo(340L);
    }

    private User createUserWithAccount(String username) {
        User user = userRepository.save(User.create(username, "password", "이삭"));
        accountRepository.save(Account.createInitial(user, price("100000.00000000")));
        return user;
    }

    private void saveClosedPosition(
            User user,
            Asset asset,
            Simulation simulation,
            PositionSide side,
            int leverage,
            String entryPrice,
            String quantity,
            String margin,
            String exitPrice,
            LocalDateTime openedAt,
            LocalDateTime closedAt
    ) {
        Position position = Position.open(
                user,
                asset,
                simulation,
                side,
                price(quantity),
                price(entryPrice),
                leverage,
                price(margin),
                openedAt
        );
        position.closeBy(price(quantity), price(exitPrice), closedAt);
        positionRepository.save(position);
    }

    private void saveLiquidatedPosition(
            User user,
            Asset asset,
            Simulation simulation,
            int leverage,
            String entryPrice,
            String quantity,
            String margin,
            LocalDateTime openedAt,
            LocalDateTime liquidatedAt
    ) {
        Position position = Position.open(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                price(quantity),
                price(entryPrice),
                leverage,
                price(margin),
                openedAt
        );
        position.liquidate(liquidatedAt);
        positionRepository.save(position);
    }

    private void saveCandle(Asset asset, LocalDateTime openTime, String closePrice) {
        BigDecimal close = price(closePrice);
        candleRepository.save(Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusSeconds(59),
                close,
                close,
                close,
                close,
                price("10.00000000"),
                price("1000.00000000")
        ));
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
