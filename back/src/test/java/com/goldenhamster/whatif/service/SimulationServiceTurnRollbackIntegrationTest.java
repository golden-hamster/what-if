package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;

import com.goldenhamster.whatif.dto.order.request.LimitOrderCreateRequest;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.Position;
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
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class SimulationServiceTurnRollbackIntegrationTest {

    private static final BigDecimal INITIAL_BALANCE = new BigDecimal("100000.00000000");
    private static final BigDecimal PRICE = new BigDecimal("100.00000000");

    @Autowired
    private SimulationService simulationService;

    @MockitoSpyBean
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
    private TransactionTemplate transactionTemplate;

    private RollbackFixture fixture;
    private Long orderId;

    @AfterEach
    void cleanup() {
        if (fixture == null) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            if (orderId != null) {
                orderRepository.findById(orderId).ifPresent(orderRepository::delete);
            }
            positionRepository.findPositionHistoryBySimulationId(fixture.simulationId())
                    .forEach(positionRepository::delete);
            simulationRepository.findById(fixture.simulationId()).ifPresent(simulationRepository::delete);
            accountRepository.findByUserId(fixture.userId()).ifPresent(accountRepository::delete);
            candleRepository.findById(fixture.candleId()).ifPresent(candleRepository::delete);
            userRepository.findById(fixture.userId()).ifPresent(userRepository::delete);
            assetRepository.findById(fixture.assetId()).ifPresent(assetRepository::delete);
        });
    }

    @Test
    void 턴_처리_중_예외가_발생하면_주문_포지션_계좌와_시뮬레이션_시간을_함께_롤백한다() {
        fixture = createFixture();
        orderId = orderService.createLimitOrder(
                fixture.userId(),
                fixture.simulationId(),
                new LimitOrderCreateRequest("BUY", new BigDecimal("1000.00000000"), 10, PRICE)
        ).orderId();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("turn processing failure");
        }).when(orderService).executePendingLimitOrders(
                any(Simulation.class),
                anyList(),
                nullable(Position.class),
                any(Candle.class),
                any(LocalDateTime.class)
        );

        assertThatThrownBy(() -> simulationService.advanceSimulationById(
                fixture.userId(),
                fixture.simulationId(),
                1
        )).isInstanceOf(IllegalStateException.class);

        transactionTemplate.executeWithoutResult(status -> {
            Simulation simulation = simulationRepository.findById(fixture.simulationId()).orElseThrow();
            Order order = orderRepository.findById(orderId).orElseThrow();
            Account account = accountRepository.findByUserId(fixture.userId()).orElseThrow();

            assertThat(simulation.getCurrentTime()).isEqualTo(fixture.startTime());
            assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
            assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
            assertThat(account.getLockedBalance()).isEqualByComparingTo("1000.00000000");
            assertThat(positionRepository.findBySimulationIdAndStatus(
                    fixture.simulationId(),
                    PositionStatus.OPEN
            )).isEmpty();
        });
    }

    private RollbackFixture createFixture() {
        return transactionTemplate.execute(status -> {
            User user = userRepository.save(User.create("turn-rollback-user", "password", "이삭"));
            accountRepository.save(Account.createInitial(user, INITIAL_BALANCE));
            Asset asset = assetRepository.save(Asset.create("ROLLBACK_BTC", "Rollback Bitcoin"));
            LocalDateTime startTime = LocalDateTime.of(2021, 1, 1, 0, 0);
            Candle candle = candleRepository.save(createCandle(asset, startTime));
            Simulation simulation = simulationRepository.save(
                    Simulation.create(user, asset, startTime, INITIAL_BALANCE)
            );
            return new RollbackFixture(
                    user.getId(),
                    asset.getId(),
                    candle.getId(),
                    simulation.getId(),
                    startTime
            );
        });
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

    private record RollbackFixture(
            Long userId,
            Long assetId,
            Long candleId,
            Long simulationId,
            LocalDateTime startTime
    ) {
    }
}
