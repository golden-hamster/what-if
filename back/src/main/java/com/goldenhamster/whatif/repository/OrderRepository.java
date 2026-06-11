package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Order;
import java.util.List;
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
}
