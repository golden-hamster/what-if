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
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "position_executions")
@Entity
public class PositionExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "position_id", nullable = false)
    private Position position;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PositionExecutionAction action;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal quantity;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal margin;

    @Column(precision = 19, scale = 8)
    private BigDecimal realizedPnl;

    private PositionExecution(
            Position position,
            Order order,
            PositionExecutionAction action,
            BigDecimal quantity,
            BigDecimal margin,
            BigDecimal realizedPnl
    ) {
        this.position = Objects.requireNonNull(position);
        this.order = Objects.requireNonNull(order);
        this.action = Objects.requireNonNull(action);
        this.quantity = Objects.requireNonNull(quantity);
        this.margin = Objects.requireNonNull(margin);
        this.realizedPnl = realizedPnl;
    }

    public static PositionExecution create(
            Position position,
            Order order,
            PositionExecutionAction action,
            BigDecimal quantity,
            BigDecimal margin,
            BigDecimal realizedPnl
    ) {
        return new PositionExecution(
                position,
                order,
                action,
                quantity,
                margin,
                realizedPnl
        );
    }
}
