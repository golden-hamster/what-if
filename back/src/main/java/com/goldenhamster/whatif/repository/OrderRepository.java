package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Order;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @Query("""
            select o
            from Order o
            where o.simulation.id = :simulationId
            order by o.id desc
            """)
    List<Order> findRecentOrdersBySimulationId(
            @Param("simulationId") Long simulationId,
            Pageable pageable
    );

    @Query("""
            select o
            from Order o
            where o.simulation.id = :simulationId
            order by o.id asc
            """)
    List<Order> findOrderHistoryBySimulationId(@Param("simulationId") Long simulationId);

    @Query("""
            select o
            from Order o
            where o.id = :orderId
              and o.user.id = :userId
            """)
    Optional<Order> findByIdAndUserId(
            @Param("orderId") Long orderId,
            @Param("userId") Long userId
    );

    @Query("""
            select o
            from Order o
            where o.id = :orderId
              and o.user.id = :userId
              and o.simulation.id = :simulationId
            """)
    Optional<Order> findByIdAndUserIdAndSimulationId(
            @Param("orderId") Long orderId,
            @Param("userId") Long userId,
            @Param("simulationId") Long simulationId
    );

    @Query("""
            select o
            from Order o
            where o.simulation.id = :simulationId
              and o.orderType = com.goldenhamster.whatif.entity.OrderType.LIMIT
              and o.status = com.goldenhamster.whatif.entity.OrderStatus.PENDING
            order by o.id asc
            """)
    List<Order> findPendingLimitOrdersBySimulationId(@Param("simulationId") Long simulationId);

    @Query("""
            select case when count(o) > 0 then true else false end
            from Order o
            where o.simulation.id = :simulationId
              and o.orderType = com.goldenhamster.whatif.entity.OrderType.LIMIT
              and o.status = com.goldenhamster.whatif.entity.OrderStatus.PENDING
            """)
    boolean existsPendingLimitOrderBySimulationId(@Param("simulationId") Long simulationId);
}
