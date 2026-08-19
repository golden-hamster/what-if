package com.goldenhamster.whatif.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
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
class OrderRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void simulation_id로_최근_주문을_최신순으로_제한_조회한다() {
        User user = userRepository.save(User.create("order-repository-user", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                simulationTime,
                price("100000.00000000")
        ));
        Order first = orderRepository.save(marketOrder(user, asset, simulation, OrderSide.BUY, simulationTime));
        Order second = orderRepository.save(marketOrder(user, asset, simulation, OrderSide.SELL, simulationTime));
        Order third = orderRepository.save(marketOrder(user, asset, simulation, OrderSide.BUY, simulationTime));

        List<Order> orders = orderRepository.findRecentOrdersBySimulationId(
                simulation.getId(),
                PageRequest.of(0, 2)
        );

        assertThat(orders).extracting(Order::getId)
                .containsExactly(third.getId(), second.getId());
        assertThat(orders).extracting(Order::getId)
                .doesNotContain(first.getId());
    }

    @Test
    void simulation_id로_대기중인_지정가_주문만_오래된순으로_조회한다() {
        User user = userRepository.save(User.create("order-repository-limit-user", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                simulationTime,
                price("100000.00000000")
        ));
        Order firstPending = orderRepository.save(limitOrder(user, asset, simulation, OrderSide.BUY));
        Order market = orderRepository.save(marketOrder(user, asset, simulation, OrderSide.BUY, simulationTime));
        Order cancelled = orderRepository.save(limitOrder(user, asset, simulation, OrderSide.SELL));
        cancelled.cancel(simulationTime);
        Order secondPending = orderRepository.save(limitOrder(user, asset, simulation, OrderSide.SELL));

        List<Order> orders = orderRepository.findPendingLimitOrdersBySimulationId(simulation.getId());

        assertThat(orders).extracting(Order::getId)
                .containsExactly(firstPending.getId(), secondPending.getId());
        assertThat(orders).extracting(Order::getId)
                .doesNotContain(market.getId(), cancelled.getId());
        assertThat(orderRepository.existsPendingLimitOrderBySimulationId(simulation.getId())).isTrue();
    }

    @Test
    void id와_user_id가_모두_일치하는_주문만_조회한다() {
        User owner = userRepository.save(User.create("order-repository-owner", "password", "이삭"));
        User other = userRepository.save(User.create("order-repository-other", "password", "민수"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime simulationTime = LocalDateTime.of(2021, 1, 1, 0, 1);
        Simulation simulation = simulationRepository.save(Simulation.create(
                owner,
                asset,
                simulationTime,
                price("100000.00000000")
        ));
        Order order = orderRepository.save(limitOrder(owner, asset, simulation, OrderSide.BUY));

        assertThat(orderRepository.findByIdAndUserId(order.getId(), owner.getId()))
                .contains(order);
        assertThat(orderRepository.findByIdAndUserId(order.getId(), other.getId()))
                .isEmpty();
    }

    private Order marketOrder(
            User user,
            Asset asset,
            Simulation simulation,
            OrderSide side,
            LocalDateTime executedAt
    ) {
        return Order.marketExecuted(
                user,
                asset,
                simulation,
                side,
                price("100.00000000"),
                10,
                price("100.00000000"),
                price("1000.00000000"),
                executedAt
        );
    }

    private Order limitOrder(
            User user,
            Asset asset,
            Simulation simulation,
            OrderSide side
    ) {
        return Order.limitPending(
                user,
                asset,
                simulation,
                side,
                price("100.00000000"),
                10,
                price("100.00000000"),
                price("1000.00000000")
        );
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
