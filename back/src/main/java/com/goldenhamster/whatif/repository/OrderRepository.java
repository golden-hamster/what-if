package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {
}
