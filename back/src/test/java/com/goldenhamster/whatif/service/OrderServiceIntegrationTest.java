package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.order.request.LimitOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.response.LimitOrderResponse;
import com.goldenhamster.whatif.dto.order.response.MarketOrderResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.OrderType;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionExecution;
import com.goldenhamster.whatif.entity.PositionExecutionAction;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.candle.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.account.InsufficientBalanceException;
import com.goldenhamster.whatif.exception.order.InvalidOrderStateException;
import com.goldenhamster.whatif.exception.position.OpenPositionNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.PositionExecutionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import jakarta.persistence.EntityManager;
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
class OrderServiceIntegrationTest {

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

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private PositionExecutionRepository positionExecutionRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void 시장가_BUY_주문은_LONG_포지션을_생성하고_증거금을_차감한다() {
        User user = createUserWithAccount("order-user-1", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "100.00000000");
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("100000.00000000")));
        MarketOrderCreateRequest request = new MarketOrderCreateRequest(
                "BUY",
                price("1000.00000000"),
                10
        );

        MarketOrderResponse response = orderService.createMarketOrder(user.getId(), request);

        Order order = orderRepository.findById(response.orderId()).orElseThrow();
        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.side()).isEqualTo(OrderSide.BUY);
        assertThat(response.positionSide()).isEqualTo(PositionSide.LONG);
        assertThat(response.executedPrice()).isEqualByComparingTo("100.00000000");
        assertThat(response.quantity()).isEqualByComparingTo("100.00000000");
        assertThat(response.liquidationPrice()).isEqualByComparingTo("90.00000000");
        assertThat(response.realizedPnl()).isNull();
        assertThat(response.profitRate()).isNull();
        assertThat(response.remainingQuantity()).isEqualByComparingTo("100.00000000");
        assertThat(response.remainingMargin()).isEqualByComparingTo("1000.00000000");
        assertThat(response.orderStatus()).isEqualTo(OrderStatus.EXECUTED);
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(order.getOrderType()).isEqualTo(OrderType.MARKET);
        assertThat(order.getSide()).isEqualTo(OrderSide.BUY);
        assertThat(order.getExecutedAt()).isEqualTo(simulationTime);
        assertThat(position.getSide()).isEqualTo(PositionSide.LONG);
        assertThat(position.getOpenedAt()).isEqualTo(simulationTime);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(account.getLockedBalance()).isEqualByComparingTo("0.00000000");
        assertThat(findPositionExecutions(position.getId()))
                .singleElement()
                .satisfies(execution -> {
                    assertThat(execution.getOrder().getId()).isEqualTo(order.getId());
                    assertThat(execution.getAction()).isEqualTo(PositionExecutionAction.OPEN);
                    assertThat(execution.getQuantity()).isEqualByComparingTo("100.00000000");
                    assertThat(execution.getMargin()).isEqualByComparingTo("1000.00000000");
                    assertThat(execution.getRealizedPnl()).isNull();
                });
    }

    @Test
    void 시장가_SELL_주문은_SHORT_포지션을_생성한다() {
        User user = createUserWithAccount("order-user-2", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "200.00000000");
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("100000.00000000")));
        MarketOrderCreateRequest request = new MarketOrderCreateRequest(
                "SELL",
                price("500.00000000"),
                20
        );

        MarketOrderResponse response = orderService.createMarketOrder(user.getId(), request);

        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        assertThat(response.side()).isEqualTo(OrderSide.SELL);
        assertThat(response.positionSide()).isEqualTo(PositionSide.SHORT);
        assertThat(response.executedPrice()).isEqualByComparingTo("200.00000000");
        assertThat(response.quantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.liquidationPrice()).isEqualByComparingTo("210.00000000");
        assertThat(response.remainingQuantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.remainingMargin()).isEqualByComparingTo("500.00000000");
        assertThat(position.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("210.00000000");
    }

    @Test
    void LONG_포지션에_BUY_주문을_보내면_LONG_포지션에_추가_진입한다() {
        User user = createUserWithAccount("order-user-3", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstCandleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondCandleOpenTime = firstCandleOpenTime.plusMinutes(1);
        saveCandle(asset, firstCandleOpenTime, "100.00000000");
        saveCandle(asset, secondCandleOpenTime, "200.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, firstCandleOpenTime.plusMinutes(1), price("100000.00000000"))
        );
        orderService.createMarketOrder(user.getId(), new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10));
        simulation.changeCurrentTime(secondCandleOpenTime.plusMinutes(1));

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10)
        );

        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.side()).isEqualTo(OrderSide.BUY);
        assertThat(response.positionSide()).isEqualTo(PositionSide.LONG);
        assertThat(response.quantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.remainingQuantity()).isEqualByComparingTo("150.00000000");
        assertThat(response.remainingMargin()).isEqualByComparingTo("2000.00000000");
        assertThat(position.getEntryPrice()).isEqualByComparingTo("133.33333333");
        assertThat(position.getQuantity()).isEqualByComparingTo("150.00000000");
        assertThat(position.getMargin()).isEqualByComparingTo("2000.00000000");
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("120.00000000");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("98000.00000000");
        assertThat(findPositionExecutions(position.getId()))
                .extracting(PositionExecution::getAction)
                .containsExactly(PositionExecutionAction.OPEN, PositionExecutionAction.ADD);
    }

    @Test
    void SHORT_포지션에_SELL_주문을_보내면_SHORT_포지션에_추가_진입한다() {
        User user = createUserWithAccount("order-user-4", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstCandleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondCandleOpenTime = firstCandleOpenTime.plusMinutes(1);
        saveCandle(asset, firstCandleOpenTime, "200.00000000");
        saveCandle(asset, secondCandleOpenTime, "100.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, firstCandleOpenTime.plusMinutes(1), price("100000.00000000"))
        );
        orderService.createMarketOrder(user.getId(), new MarketOrderCreateRequest("SELL", price("1000.00000000"), 10));
        simulation.changeCurrentTime(secondCandleOpenTime.plusMinutes(1));

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("SELL", price("1000.00000000"), 10)
        );

        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        assertThat(response.side()).isEqualTo(OrderSide.SELL);
        assertThat(response.positionSide()).isEqualTo(PositionSide.SHORT);
        assertThat(response.quantity()).isEqualByComparingTo("100.00000000");
        assertThat(position.getEntryPrice()).isEqualByComparingTo("133.33333333");
        assertThat(position.getQuantity()).isEqualByComparingTo("150.00000000");
        assertThat(position.getMargin()).isEqualByComparingTo("2000.00000000");
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("146.66666666");
    }

    @Test
    void LONG_포지션보다_작은_SELL_주문을_보내면_LONG_포지션을_부분_종료한다() {
        User user = createUserWithAccount("order-user-5", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstCandleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondCandleOpenTime = firstCandleOpenTime.plusMinutes(1);
        saveCandle(asset, firstCandleOpenTime, "100.00000000");
        saveCandle(asset, secondCandleOpenTime, "110.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, firstCandleOpenTime.plusMinutes(1), price("100000.00000000"))
        );
        orderService.createMarketOrder(user.getId(), new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10));
        simulation.changeCurrentTime(secondCandleOpenTime.plusMinutes(1));

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("SELL", price("500.00000000"), 10)
        );

        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.positionSide()).isEqualTo(PositionSide.LONG);
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(response.quantity()).isEqualByComparingTo("45.45454545");
        assertThat(response.realizedPnl()).isEqualByComparingTo("454.54545450");
        assertThat(response.profitRate()).isEqualByComparingTo("100.0000");
        assertThat(response.remainingQuantity()).isEqualByComparingTo("54.54545455");
        assertThat(response.remainingMargin()).isEqualByComparingTo("545.45454550");
        assertThat(position.getQuantity()).isEqualByComparingTo("54.54545455");
        assertThat(position.getMargin()).isEqualByComparingTo("545.45454550");
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("90.00000000");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99909.09090900");
        assertThat(findPositionExecutions(position.getId()))
                .extracting(PositionExecution::getAction)
                .containsExactly(PositionExecutionAction.OPEN, PositionExecutionAction.REDUCE);
        assertThat(findPositionExecutions(position.getId()).get(1).getRealizedPnl())
                .isEqualByComparingTo("454.54545450");
    }

    @Test
    void SHORT_포지션보다_작은_BUY_주문을_보내면_SHORT_포지션을_부분_종료한다() {
        User user = createUserWithAccount("order-user-6", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstCandleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondCandleOpenTime = firstCandleOpenTime.plusMinutes(1);
        saveCandle(asset, firstCandleOpenTime, "100.00000000");
        saveCandle(asset, secondCandleOpenTime, "90.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, firstCandleOpenTime.plusMinutes(1), price("100000.00000000"))
        );
        orderService.createMarketOrder(user.getId(), new MarketOrderCreateRequest("SELL", price("1000.00000000"), 10));
        simulation.changeCurrentTime(secondCandleOpenTime.plusMinutes(1));

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("450.00000000"), 10)
        );

        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.positionSide()).isEqualTo(PositionSide.SHORT);
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(response.quantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.realizedPnl()).isEqualByComparingTo("500.00000000");
        assertThat(response.remainingQuantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.remainingMargin()).isEqualByComparingTo("500.00000000");
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("110.00000000");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("100000.00000000");
    }

    @Test
    void LONG_포지션과_같은_수량의_SELL_주문을_보내면_LONG_포지션을_전체_종료한다() {
        User user = createUserWithAccount("order-user-7", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstCandleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondCandleOpenTime = firstCandleOpenTime.plusMinutes(1);
        saveCandle(asset, firstCandleOpenTime, "100.00000000");
        saveCandle(asset, secondCandleOpenTime, "110.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, firstCandleOpenTime.plusMinutes(1), price("100000.00000000"))
        );
        orderService.createMarketOrder(user.getId(), new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10));
        simulation.changeCurrentTime(secondCandleOpenTime.plusMinutes(1));

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("SELL", price("1100.00000000"), 10)
        );

        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(response.liquidationPrice()).isNull();
        assertThat(response.realizedPnl()).isEqualByComparingTo("1000.00000000");
        assertThat(response.remainingQuantity()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.remainingMargin()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(position.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("110.00000000");
        assertThat(position.getClosedAt()).isEqualTo(secondCandleOpenTime.plusMinutes(1));
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("101000.00000000");
        assertThat(findPositionExecutions(position.getId()))
                .extracting(PositionExecution::getAction)
                .containsExactly(PositionExecutionAction.OPEN, PositionExecutionAction.CLOSE);
    }

    @Test
    void SHORT_포지션과_같은_수량의_BUY_주문을_보내면_SHORT_포지션을_전체_종료한다() {
        User user = createUserWithAccount("order-user-8", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstCandleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondCandleOpenTime = firstCandleOpenTime.plusMinutes(1);
        saveCandle(asset, firstCandleOpenTime, "100.00000000");
        saveCandle(asset, secondCandleOpenTime, "90.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, firstCandleOpenTime.plusMinutes(1), price("100000.00000000"))
        );
        orderService.createMarketOrder(user.getId(), new MarketOrderCreateRequest("SELL", price("1000.00000000"), 10));
        simulation.changeCurrentTime(secondCandleOpenTime.plusMinutes(1));

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("900.00000000"), 10)
        );

        Position position = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(response.realizedPnl()).isEqualByComparingTo("1000.00000000");
        assertThat(position.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("90.00000000");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("101000.00000000");
    }

    @Test
    void LONG_포지션보다_큰_SELL_주문을_보내면_LONG을_닫고_SHORT로_전환한다() {
        User user = createUserWithAccount("order-user-9", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "100.00000000");
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("100000.00000000")));
        MarketOrderResponse opened = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10)
        );

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("SELL", price("1500.00000000"), 10)
        );

        Position closedLong = positionRepository.findById(opened.positionId()).orElseThrow();
        Position openedShort = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(closedLong.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(openedShort.getStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(response.positionSide()).isEqualTo(PositionSide.SHORT);
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(response.quantity()).isEqualByComparingTo("150.00000000");
        assertThat(response.realizedPnl()).isEqualByComparingTo("0.00000000");
        assertThat(response.remainingQuantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.remainingMargin()).isEqualByComparingTo("500.00000000");
        assertThat(openedShort.getLiquidationPrice()).isEqualByComparingTo("110.00000000");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99500.00000000");
        List<PositionExecution> reversalExecutions = positionExecutionRepository.findAllByPositionIds(
                        List.of(closedLong.getId(), openedShort.getId())
                ).stream()
                .filter(execution -> execution.getOrder().getId().equals(response.orderId()))
                .toList();
        assertThat(reversalExecutions).hasSize(2);
        assertThat(reversalExecutions)
                .anySatisfy(execution -> {
                    assertThat(execution.getPosition().getId()).isEqualTo(closedLong.getId());
                    assertThat(execution.getAction()).isEqualTo(PositionExecutionAction.CLOSE);
                    assertThat(execution.getQuantity()).isEqualByComparingTo("100.00000000");
                })
                .anySatisfy(execution -> {
                    assertThat(execution.getPosition().getId()).isEqualTo(openedShort.getId());
                    assertThat(execution.getAction()).isEqualTo(PositionExecutionAction.OPEN);
                    assertThat(execution.getQuantity()).isEqualByComparingTo("50.00000000");
                });
    }

    @Test
    void SHORT_포지션보다_큰_BUY_주문을_보내면_SHORT를_닫고_LONG으로_전환한다() {
        User user = createUserWithAccount("order-user-10", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "100.00000000");
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("100000.00000000")));
        MarketOrderResponse opened = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("SELL", price("1000.00000000"), 10)
        );

        MarketOrderResponse response = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1500.00000000"), 10)
        );

        Position closedShort = positionRepository.findById(opened.positionId()).orElseThrow();
        Position openedLong = positionRepository.findById(response.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(closedShort.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(openedLong.getStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(response.positionSide()).isEqualTo(PositionSide.LONG);
        assertThat(response.remainingQuantity()).isEqualByComparingTo("50.00000000");
        assertThat(response.remainingMargin()).isEqualByComparingTo("500.00000000");
        assertThat(openedLong.getLiquidationPrice()).isEqualByComparingTo("90.00000000");
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99500.00000000");
    }

    @Test
    void closeAll은_LONG_포지션을_전량_종료하고_반대_포지션을_생성하지_않는다() {
        User user = createUserWithAccount("order-user-close-all-1", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstCandleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondCandleOpenTime = firstCandleOpenTime.plusMinutes(1);
        saveCandle(asset, firstCandleOpenTime, "100.00000000");
        saveCandle(asset, secondCandleOpenTime, "110.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, firstCandleOpenTime.plusMinutes(1), price("100000.00000000"))
        );
        MarketOrderResponse opened = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10)
        );
        simulation.changeCurrentTime(secondCandleOpenTime.plusMinutes(1));

        MarketOrderResponse response = orderService.closeAllPosition(user.getId());

        Position position = positionRepository.findById(opened.positionId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.side()).isEqualTo(OrderSide.SELL);
        assertThat(response.positionId()).isEqualTo(opened.positionId());
        assertThat(response.positionSide()).isEqualTo(PositionSide.LONG);
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(response.quantity()).isEqualByComparingTo("100.00000000");
        assertThat(response.margin()).isEqualByComparingTo("1000.00000000");
        assertThat(response.realizedPnl()).isEqualByComparingTo("1000.00000000");
        assertThat(response.remainingQuantity()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.remainingMargin()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(position.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN))
                .isEmpty();
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("101000.00000000");
    }

    @Test
    void 열린_포지션이_없으면_closeAll을_실행할_수_없다() {
        User user = createUserWithAccount("order-user-close-all-2", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, candleOpenTime, "100.00000000");
        simulationRepository.save(Simulation.create(user, asset, candleOpenTime.plusMinutes(1), price("100000.00000000")));

        assertThatThrownBy(() -> orderService.closeAllPosition(user.getId()))
                .isInstanceOf(OpenPositionNotFoundException.class)
                .hasMessage("정리할 열린 포지션이 없습니다.");
    }

    @Test
    void 지정가_BUY_주문은_PENDING으로_저장하고_증거금을_잠근다() {
        User user = createUserWithAccount("limit-order-user-1", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("100000.00000000")));
        LimitOrderCreateRequest request = new LimitOrderCreateRequest(
                "BUY",
                price("1000.00000000"),
                10,
                price("100.00000000")
        );

        LimitOrderResponse response = orderService.createLimitOrder(user.getId(), request);

        Order order = orderRepository.findById(response.orderId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.side()).isEqualTo(OrderSide.BUY);
        assertThat(response.quantity()).isEqualByComparingTo("100.00000000");
        assertThat(response.leverage()).isEqualTo(10);
        assertThat(response.limitPrice()).isEqualByComparingTo("100.00000000");
        assertThat(response.margin()).isEqualByComparingTo("1000.00000000");
        assertThat(response.orderStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.executedAt()).isNull();
        assertThat(response.cancelledAt()).isNull();
        assertThat(order.getOrderType()).isEqualTo(OrderType.LIMIT);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.getExecutedPrice()).isNull();
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(account.getLockedBalance()).isEqualByComparingTo("1000.00000000");
    }

    @Test
    void 지정가_주문을_취소하면_잠긴_증거금을_사용_가능_잔액으로_복구한다() {
        User user = createUserWithAccount("limit-order-user-2", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("100000.00000000")));
        LimitOrderResponse created = orderService.createLimitOrder(
                user.getId(),
                new LimitOrderCreateRequest("SELL", price("500.00000000"), 20, price("200.00000000"))
        );

        LimitOrderResponse response = orderService.cancelLimitOrder(user.getId(), created.orderId());

        Order order = orderRepository.findById(response.orderId()).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(response.orderStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(response.cancelledAt()).isEqualTo(simulationTime);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancelledAt()).isEqualTo(simulationTime);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("100000.00000000");
        assertThat(account.getLockedBalance()).isEqualByComparingTo("0.00000000");
    }

    @Test
    void 대기중이_아닌_지정가_주문은_취소할_수_없다() {
        User user = createUserWithAccount("limit-order-user-3", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("100000.00000000")));
        LimitOrderResponse created = orderService.createLimitOrder(
                user.getId(),
                new LimitOrderCreateRequest("BUY", price("1000.00000000"), 10, price("100.00000000"))
        );
        orderService.cancelLimitOrder(user.getId(), created.orderId());

        assertThatThrownBy(() -> orderService.cancelLimitOrder(user.getId(), created.orderId()))
                .isInstanceOf(InvalidOrderStateException.class)
                .hasMessage("대기 중인 지정가 주문만 취소할 수 있습니다.");
    }

    @Test
    void 종료된_simulation에서는_시장가_주문을_생성할_수_없다() {
        User user = createUserWithAccount("order-user-closed-1", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "100.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, simulationTime, price("100000.00000000"))
        );
        simulation.finish(
                price("100000.00000000"),
                price("0.0000"),
                simulationTime
        );
        MarketOrderCreateRequest request = new MarketOrderCreateRequest(
                "BUY",
                price("1000.00000000"),
                10
        );

        assertThatThrownBy(() -> orderService.createMarketOrder(user.getId(), request))
                .isInstanceOf(SimulationNotFoundException.class)
                .hasMessage("진행 중인 시뮬레이션이 없습니다.");
    }

    @Test
    void 종료된_simulation에서는_지정가_주문을_생성할_수_없다() {
        User user = createUserWithAccount("limit-order-user-closed-1", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, simulationTime, price("100000.00000000"))
        );
        simulation.finish(
                price("100000.00000000"),
                price("0.0000"),
                simulationTime
        );
        LimitOrderCreateRequest request = new LimitOrderCreateRequest(
                "BUY",
                price("1000.00000000"),
                10,
                price("100.00000000")
        );

        assertThatThrownBy(() -> orderService.createLimitOrder(user.getId(), request))
                .isInstanceOf(SimulationNotFoundException.class)
                .hasMessage("진행 중인 시뮬레이션이 없습니다.");
    }

    @Test
    void 종료된_simulation에서는_closeAll을_실행할_수_없다() {
        User user = createUserWithAccount("order-user-closed-2", "100000.00000000");
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "100.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, simulationTime, price("100000.00000000"))
        );
        account.withdrawAvailableBalance(price("1000.00000000"));
        positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                price("100.00000000"),
                price("100.00000000"),
                10,
                price("1000.00000000"),
                simulationTime
        ));
        simulation.finish(
                price("99000.00000000"),
                price("-1.0000"),
                simulationTime
        );

        assertThatThrownBy(() -> orderService.closeAllPosition(user.getId()))
                .isInstanceOf(SimulationNotFoundException.class)
                .hasMessage("진행 중인 시뮬레이션이 없습니다.");
    }

    @Test
    void 사용_가능_잔액보다_큰_신규_진입_증거금이면_시장가_주문을_생성할_수_없다() {
        User user = createUserWithAccount("order-user-11", "1000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "100.00000000");
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("1000.00000000")));
        MarketOrderCreateRequest request = new MarketOrderCreateRequest(
                "BUY",
                price("1000.00000001"),
                10
        );

        assertThatThrownBy(() -> orderService.createMarketOrder(user.getId(), request))
                .isInstanceOf(InsufficientBalanceException.class)
                .hasMessage("사용 가능한 잔액이 부족합니다.");
    }

    @Test
    void 사용_가능_잔액보다_큰_증거금이면_지정가_주문을_생성할_수_없다() {
        User user = createUserWithAccount("limit-order-user-4", "1000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        simulationRepository.save(Simulation.create(user, asset, simulationTime, price("1000.00000000")));
        LimitOrderCreateRequest request = new LimitOrderCreateRequest(
                "BUY",
                price("1000.00000001"),
                10,
                price("100.00000000")
        );

        assertThatThrownBy(() -> orderService.createLimitOrder(user.getId(), request))
                .isInstanceOf(InsufficientBalanceException.class)
                .hasMessage("사용 가능한 잔액이 부족합니다.");
    }

    @Test
    void 진행중인_candle은_시장가_체결에_사용하지_않는다() {
        User user = createUserWithAccount("order-user-12", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime currentTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, currentTime, "100.00000000");
        simulationRepository.save(Simulation.create(user, asset, currentTime, price("100000.00000000")));
        MarketOrderCreateRequest request = new MarketOrderCreateRequest(
                "BUY",
                price("1000.00000000"),
                10
        );

        assertThatThrownBy(() -> orderService.createMarketOrder(user.getId(), request))
                .isInstanceOf(CandleDataNotFoundException.class);
    }

    private User createUserWithAccount(String username, String balance) {
        User user = userRepository.save(User.create(username, "password", "이삭"));
        Account account = accountRepository.save(Account.createInitial(user, price(balance)));
        entityManager.flush();
        entityManager.detach(account);
        return user;
    }

    private void saveCandle(Asset asset, LocalDateTime openTime, String closePrice) {
        candleRepository.save(Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusSeconds(59),
                price(closePrice),
                price("210.00000000"),
                price("90.00000000"),
                price(closePrice),
                price("10.00000000"),
                price("1000.00000000")
        ));
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }

    private List<PositionExecution> findPositionExecutions(Long positionId) {
        return positionExecutionRepository.findAllByPositionIds(List.of(positionId));
    }
}
