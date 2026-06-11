package com.goldenhamster.whatif.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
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

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
