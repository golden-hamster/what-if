package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.goldenhamster.whatif.dto.order.request.LimitOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.simulation.response.SimulationAdvanceResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationTradingOrderResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
class SimulationServiceTurnProcessingIntegrationTest {

    private static final BigDecimal INITIAL_BALANCE = new BigDecimal("100000.00000000");
    private static final BigDecimal PRICE = new BigDecimal("100.00000000");

    @Autowired
    private SimulationService simulationService;

    @Autowired
    private OrderService orderService;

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

    @MockitoSpyBean
    private OrderRepository orderRepository;

    @MockitoSpyBean
    private PositionRepository positionRepository;

    @ParameterizedTest
    @ValueSource(ints = {1, 5, 20, 50, 100})
    void 진행_개수와_관계없이_PENDING_주문과_OPEN_포지션은_각각_한_번만_조회한다(int count) {
        TurnFixture fixture = createFixture("turn-query-user-" + count, count);
        clearInvocations(orderRepository);
        clearInvocations(positionRepository);

        SimulationAdvanceResponse response = simulationService.advanceSimulationById(
                fixture.user().getId(),
                fixture.simulation().getId(),
                count
        );

        assertThat(response.candlesByTimeframe().get("1m")).hasSize(count);
        verifyTurnStateQueries(fixture.simulation());
    }

    @Test
    void OPEN_포지션과_PENDING_주문이_있어도_캔들_100개_진행에서_각각_한_번만_조회한다() {
        TurnFixture fixture = createFixture("turn-state-query-user", 101);
        fixture.simulation().changeCurrentTime(fixture.startTime().plusMinutes(1));
        orderService.createMarketOrder(
                fixture.user().getId(),
                fixture.simulation().getId(),
                new MarketOrderCreateRequest("BUY", new BigDecimal("1000.00000000"), 1)
        );
        orderService.createLimitOrder(
                fixture.user().getId(),
                fixture.simulation().getId(),
                new LimitOrderCreateRequest(
                        "BUY",
                        new BigDecimal("100.00000000"),
                        1,
                        new BigDecimal("1.00000000")
                )
        );
        clearInvocations(orderRepository);
        clearInvocations(positionRepository);

        SimulationAdvanceResponse response = simulationService.advanceSimulationById(
                fixture.user().getId(),
                fixture.simulation().getId(),
                100
        );

        assertThat(response.trading().position().side()).isEqualTo(PositionSide.LONG);
        verifyTurnStateQueries(fixture.simulation());
    }

    @Test
    void 같은_캔들에서_여러_PENDING_주문이_체결되면_갱신된_포지션을_다음_주문에_사용한다() {
        TurnFixture fixture = createFixture("turn-sequential-orders-user", 1);
        orderService.createLimitOrder(
                fixture.user().getId(),
                fixture.simulation().getId(),
                new LimitOrderCreateRequest(
                        "BUY",
                        new BigDecimal("1000.00000000"),
                        10,
                        PRICE
                )
        );
        orderService.createLimitOrder(
                fixture.user().getId(),
                fixture.simulation().getId(),
                new LimitOrderCreateRequest(
                        "SELL",
                        new BigDecimal("1500.00000000"),
                        10,
                        PRICE
                )
        );

        SimulationAdvanceResponse response = simulationService.advanceSimulationById(
                fixture.user().getId(),
                fixture.simulation().getId(),
                1
        );

        assertThat(response.trading().position().side()).isEqualTo(PositionSide.SHORT);
        assertThat(response.trading().position().quantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.trading().position().margin()).isEqualByComparingTo("500.00000000");
        assertThat(response.trading().orders())
                .extracting(SimulationTradingOrderResponse::status)
                .containsOnly(OrderStatus.EXECUTED);
    }

    private void verifyTurnStateQueries(Simulation simulation) {
        assertAll(
                () -> verify(orderRepository, times(1))
                        .findPendingLimitOrdersBySimulationId(simulation.getId()),
                () -> verify(positionRepository, times(1))
                        .findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
        );
    }

    private TurnFixture createFixture(String username, int candleCount) {
        User user = userRepository.save(User.create(username, "password", "이삭"));
        accountRepository.save(Account.createInitial(user, INITIAL_BALANCE));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime startTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        Simulation simulation = simulationRepository.save(Simulation.create(user, asset, startTime, INITIAL_BALANCE));
        candleRepository.saveAll(createCandles(asset, startTime, candleCount));
        return new TurnFixture(user, simulation, startTime);
    }

    private List<Candle> createCandles(Asset asset, LocalDateTime startTime, int count) {
        return IntStream.range(0, count)
                .mapToObj(index -> createCandle(asset, startTime.plusMinutes(index)))
                .toList();
    }

    private Candle createCandle(Asset asset, LocalDateTime openTime) {
        return Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusMinutes(1).minusSeconds(1),
                PRICE,
                PRICE,
                PRICE,
                PRICE,
                BigDecimal.ONE,
                PRICE
        );
    }

    private record TurnFixture(
            User user,
            Simulation simulation,
            LocalDateTime startTime
    ) {
    }
}
