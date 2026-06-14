package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.simulation.response.SimulationAdvanceResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandlesResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.AssetNotFoundException;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.SimulationAlreadyExistsException;
import com.goldenhamster.whatif.exception.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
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

    @Autowired
    private PositionRepository positionRepository;

    @Test
    void BTC_1분봉_범위에서_simulation을_생성한다() {
        User user = createUserWithAccount("user1");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        saveCandle(asset, start.plusMinutes(10));

        SimulationResponse response = simulationService.createSimulation(user.getId());

        Simulation simulation = simulationRepository.findById(response.simulationId()).orElseThrow();
        assertThat(simulation.getUser().getId()).isEqualTo(user.getId());
        assertThat(simulation.getAsset().getSymbol()).isEqualTo("BTC");
        assertThat(simulation.getStartTime()).isBetween(start.plusMinutes(1), start.plusMinutes(10));
        assertThat(simulation.getCurrentTime()).isEqualTo(simulation.getStartTime());
        assertThat(simulation.getStatus()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(simulation.getInitialAsset()).isEqualByComparingTo("100000.00000000");
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.status()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(response.initialAsset()).isEqualByComparingTo("100000.00000000");
    }

    @Test
    void BTC_1분봉_candle이_2020년_이전부터_있어도_2020년_이후에서_simulation을_생성한다() {
        User user = createUserWithAccount("user11");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime minimumStartTime = LocalDateTime.of(2020, 1, 1, 0, 0);
        saveCandle(asset, LocalDateTime.of(2019, 1, 1, 0, 0));
        saveCandle(asset, LocalDateTime.of(2019, 12, 31, 23, 0));
        saveCandle(asset, minimumStartTime);

        SimulationResponse response = simulationService.createSimulation(user.getId());

        Simulation simulation = simulationRepository.findById(response.simulationId()).orElseThrow();
        assertThat(simulation.getStartTime()).isAfterOrEqualTo(minimumStartTime);
    }

    @Test
    void 내_simulation을_조회한다() {
        User user = createUserWithAccount("user4");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);

        SimulationResponse created = simulationService.createSimulation(user.getId());

        SimulationResponse response = simulationService.getSimulationByUserId(user.getId());

        assertThat(response.simulationId()).isEqualTo(created.simulationId());
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.status()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(response.initialAsset()).isEqualByComparingTo("100000.00000000");
    }

    @Test
    void 내_simulation이_없으면_조회에_실패한다() {
        User user = createUserWithAccount("user5");

        assertThatThrownBy(() -> simulationService.getSimulationByUserId(user.getId()))
                .isInstanceOf(SimulationNotFoundException.class)
                .hasMessage("진행 중인 시뮬레이션이 없습니다.");
    }

    @Test
    void 같은_사용자는_simulation을_두_번_생성할_수_없다() {
        User user = createUserWithAccount("user6");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);

        simulationService.createSimulation(user.getId());

        assertThatThrownBy(() -> simulationService.createSimulation(user.getId()))
                .isInstanceOf(SimulationAlreadyExistsException.class)
                .hasMessage("이미 생성된 시뮬레이션이 있습니다.");
    }

    @Test
    void 내_simulation의_current_time_이하_최근_candle을_조회한다() {
        User user = createUserWithAccount("user7");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        saveCandle(asset, start.plusMinutes(1), "101");
        saveCandle(asset, start.plusMinutes(2), "102");
        saveCandle(asset, start.plusMinutes(3), "103");
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(3),
                new BigDecimal("100000.00000000")
        ));

        SimulationCandlesResponse response = simulationService.getSimulationCandlesByUserId(user.getId(), "1m", 3);

        assertThat(response.timeframe()).isEqualTo("1m");
        assertThat(response.candles()).hasSize(3);
        assertThat(response.candles()).extracting("sequence")
                .containsExactly(1, 2, 3);
        assertThat(response.candles()).extracting("openPrice")
                .containsExactly(price("100"), price("101"), price("102"));
    }

    @Test
    void 지원하지_않는_timeframe이면_candle_조회에_실패한다() {
        User user = createUserWithAccount("user8");

        assertThatThrownBy(() -> simulationService.getSimulationCandlesByUserId(user.getId(), "5m", 100))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("지원하지 않는 timeframe입니다.");
    }

    @Test
    void limit이_1보다_작으면_candle_조회에_실패한다() {
        User user = createUserWithAccount("user9");

        assertThatThrownBy(() -> simulationService.getSimulationCandlesByUserId(user.getId(), "1m", 0))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("limit은 1 이상 500 이하로 요청해야 합니다.");
    }

    @Test
    void limit이_최대값보다_크면_candle_조회에_실패한다() {
        User user = createUserWithAccount("user10");

        assertThatThrownBy(() -> simulationService.getSimulationCandlesByUserId(user.getId(), "1m", 501))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("limit은 1 이상 500 이하로 요청해야 합니다.");
    }

    @Test
    void simulation을_요청한_candle_개수만큼_진행한다() {
        User user = createUserWithAccount("user12");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        saveCandle(asset, start.plusMinutes(1), "101");
        saveCandle(asset, start.plusMinutes(2), "102");
        saveCandle(asset, start.plusMinutes(3), "103");
        saveCandle(asset, start.plusMinutes(4), "104");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 5);

        assertThat(simulation.getCurrentTime()).isEqualTo(start.plusMinutes(5));
        assertThat(response.timeframe()).isEqualTo("1m");
        assertThat(response.candles()).hasSize(5);
        assertThat(response.candles()).extracting("sequence")
                .containsExactly(1, 2, 3, 4, 5);
        assertThat(response.candles()).extracting("openPrice")
                .containsExactly(price("100"), price("101"), price("102"), price("103"), price("104"));
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void 지원하지_않는_진행_단위이면_simulation_진행에_실패한다() {
        User user = createUserWithAccount("user13");

        assertThatThrownBy(() -> simulationService.advanceSimulationByUserId(user.getId(), 2))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("지원하지 않는 진행 단위입니다.");
    }

    @Test
    void 진행할_candle이_없으면_simulation_진행에_실패한다() {
        User user = createUserWithAccount("user14");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                new BigDecimal("100000.00000000")
        ));

        assertThatThrownBy(() -> simulationService.advanceSimulationByUserId(user.getId(), 1))
                .isInstanceOf(CandleDataNotFoundException.class)
                .hasMessage("진행할 캔들 데이터가 없습니다.");
    }

    @Test
    void LONG_position은_candle_low가_청산가에_닿으면_청산된다() {
        User user = createUserWithAccount("user15");
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100", "105", "89", "95");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        account.withdrawAvailableBalance(price("1000.00000000"));
        Position position = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                price("100.00000000"),
                price("100.00000000"),
                10,
                price("1000.00000000"),
                start
        ));

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 1);

        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("90.00000000");
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("-1000.00000000");
        assertThat(position.getProfitRate()).isEqualByComparingTo("-100.0000");
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(1));
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void SHORT_position은_candle_high가_청산가에_닿으면_청산된다() {
        User user = createUserWithAccount("user16");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100", "111", "95", "105");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        Position position = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.SHORT,
                price("100.00000000"),
                price("100.00000000"),
                10,
                price("1000.00000000"),
                start
        ));

        simulationService.advanceSimulationByUserId(user.getId(), 1);

        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("110.00000000");
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("-1000.00000000");
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(1));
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
        saveCandle(asset, openTime, "100");
    }

    private void saveCandle(Asset asset, LocalDateTime openTime, String openPrice) {
        saveCandle(asset, openTime, openPrice, "101", "99", "100.5");
    }

    private void saveCandle(
            Asset asset,
            LocalDateTime openTime,
            String openPrice,
            String highPrice,
            String lowPrice,
            String closePrice
    ) {
        candleRepository.save(Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusSeconds(59),
                price(openPrice),
                price(highPrice),
                price(lowPrice),
                price(closePrice),
                price("10"),
                price("1000")
        ));
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
