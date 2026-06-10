package com.goldenhamster.whatif.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "orders")
@Entity
public class Order extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "simulation_id", nullable = false)
    private Simulation simulation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderType orderType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderSide side;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal quantity;

    @Column(nullable = false)
    private int leverage;

    @Column(precision = 19, scale = 8)
    private BigDecimal limitPrice;

    @Column(precision = 19, scale = 8)
    private BigDecimal executedPrice;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal margin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    private LocalDateTime executedAt;

    private LocalDateTime cancelledAt;

    private Order(
            User user,
            Asset asset,
            Simulation simulation,
            OrderType orderType,
            OrderSide side,
            BigDecimal quantity,
            int leverage,
            BigDecimal limitPrice,
            BigDecimal executedPrice,
            BigDecimal margin,
            OrderStatus status,
            LocalDateTime executedAt
    ) {
        this.user = user;
        this.asset = asset;
        this.simulation = simulation;
        this.orderType = orderType;
        this.side = side;
        this.quantity = quantity;
        this.leverage = leverage;
        this.limitPrice = limitPrice;
        this.executedPrice = executedPrice;
        this.margin = margin;
        this.status = status;
        this.executedAt = executedAt;
    }

    public static Order marketExecuted(
            User user,
            Asset asset,
            Simulation simulation,
            OrderSide side,
            BigDecimal quantity,
            int leverage,
            BigDecimal executedPrice,
            BigDecimal margin,
            LocalDateTime executedAt
    ) {
        return new Order(
                user,
                asset,
                simulation,
                OrderType.MARKET,
                side,
                quantity,
                leverage,
                null,
                executedPrice,
                margin,
                OrderStatus.EXECUTED,
                executedAt
        );
    }
}
