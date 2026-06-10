package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.response.MarketOrderResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.OrderType;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.InsufficientBalanceException;
import com.goldenhamster.whatif.exception.OpenPositionAlreadyExistsException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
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
        assertThat(response.orderStatus()).isEqualTo(OrderStatus.EXECUTED);
        assertThat(response.positionStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(order.getOrderType()).isEqualTo(OrderType.MARKET);
        assertThat(order.getSide()).isEqualTo(OrderSide.BUY);
        assertThat(order.getExecutedAt()).isEqualTo(simulationTime);
        assertThat(position.getSide()).isEqualTo(PositionSide.LONG);
        assertThat(position.getOpenedAt()).isEqualTo(simulationTime);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(account.getLockedBalance()).isEqualByComparingTo("0.00000000");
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
        assertThat(position.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("210.00000000");
    }

    @Test
    void OPEN_포지션이_있으면_시장가_주문을_생성할_수_없다() {
        User user = createUserWithAccount("order-user-3", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime candleOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime simulationTime = candleOpenTime.plusMinutes(1);
        saveCandle(asset, candleOpenTime, "100.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, simulationTime, price("100000.00000000"))
        );
        positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                price("10.00000000"),
                price("100.00000000"),
                10,
                price("100.00000000"),
                simulationTime
        ));
        MarketOrderCreateRequest request = new MarketOrderCreateRequest(
                "BUY",
                price("1000.00000000"),
                10
        );

        assertThatThrownBy(() -> orderService.createMarketOrder(user.getId(), request))
                .isInstanceOf(OpenPositionAlreadyExistsException.class)
                .hasMessage("이미 열린 포지션이 있습니다.");
    }

    @Test
    void 사용_가능_잔액보다_큰_증거금이면_시장가_주문을_생성할_수_없다() {
        User user = createUserWithAccount("order-user-4", "1000.00000000");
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
    void 진행중인_candle은_시장가_체결에_사용하지_않는다() {
        User user = createUserWithAccount("order-user-5", "100000.00000000");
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
        accountRepository.save(Account.createInitial(user, price(balance)));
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
}
