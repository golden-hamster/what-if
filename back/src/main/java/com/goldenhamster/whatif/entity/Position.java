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
import java.math.RoundingMode;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "positions")
@Entity
public class Position {

    private static final int PRICE_SCALE = 8;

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
    private PositionSide side;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal quantity;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal entryPrice;

    @Column(precision = 19, scale = 8)
    private BigDecimal exitPrice;

    @Column(nullable = false)
    private int leverage;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal margin;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal liquidationPrice;

    @Column(precision = 19, scale = 8)
    private BigDecimal realizedPnl;

    @Column(precision = 10, scale = 4)
    private BigDecimal profitRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PositionStatus status;

    @Column(nullable = false)
    private LocalDateTime openedAt;

    private LocalDateTime closedAt;

    private Position(
            User user,
            Asset asset,
            Simulation simulation,
            PositionSide side,
            BigDecimal quantity,
            BigDecimal entryPrice,
            int leverage,
            BigDecimal margin,
            BigDecimal liquidationPrice,
            PositionStatus status,
            LocalDateTime openedAt
    ) {
        this.user = user;
        this.asset = asset;
        this.simulation = simulation;
        this.side = side;
        this.quantity = quantity;
        this.entryPrice = entryPrice;
        this.leverage = leverage;
        this.margin = margin;
        this.liquidationPrice = liquidationPrice;
        this.status = status;
        this.openedAt = openedAt;
    }

    public static Position open(
            User user,
            Asset asset,
            Simulation simulation,
            PositionSide side,
            BigDecimal quantity,
            BigDecimal entryPrice,
            int leverage,
            BigDecimal margin,
            LocalDateTime openedAt
    ) {
        BigDecimal liquidationPrice = calculateLiquidationPrice(side, entryPrice, leverage);
        return new Position(
                user,
                asset,
                simulation,
                side,
                quantity,
                entryPrice,
                leverage,
                margin,
                liquidationPrice,
                PositionStatus.OPEN,
                openedAt
        );
    }

    private static BigDecimal calculateLiquidationPrice(PositionSide side, BigDecimal entryPrice, int leverage) {
        BigDecimal leverageRate = BigDecimal.ONE.divide(BigDecimal.valueOf(leverage), 16, RoundingMode.HALF_UP);
        if (side == PositionSide.LONG) {
            return entryPrice.multiply(BigDecimal.ONE.subtract(leverageRate))
                    .setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        }
        return entryPrice.multiply(BigDecimal.ONE.add(leverageRate))
                .setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }
}
