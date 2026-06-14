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
    private static final int QUANTITY_SCALE = 8;
    private static final int MONEY_SCALE = 8;
    private static final int PROFIT_RATE_SCALE = 4;
    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO = new BigDecimal("0.00000000");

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
        BigDecimal liquidationPrice = calculateLiquidationPrice(side, entryPrice, quantity, margin);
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

    public boolean isSameDirection(OrderSide orderSide) {
        return side == PositionSide.from(orderSide);
    }

    public void increase(
            BigDecimal addedQuantity,
            BigDecimal executedPrice,
            int leverage,
            BigDecimal addedMargin
    ) {
        BigDecimal currentNotional = entryPrice.multiply(quantity);
        BigDecimal addedNotional = executedPrice.multiply(addedQuantity);
        BigDecimal totalQuantity = quantity.add(addedQuantity).setScale(QUANTITY_SCALE, RoundingMode.DOWN);

        entryPrice = currentNotional.add(addedNotional)
                .divide(totalQuantity, PRICE_SCALE, RoundingMode.HALF_UP);
        quantity = totalQuantity;
        margin = margin.add(addedMargin).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.leverage = leverage;
        liquidationPrice = calculateLiquidationPrice(side, entryPrice, quantity, margin);
    }

    public PositionCloseResult closeBy(
            BigDecimal requestedCloseQuantity,
            BigDecimal exitPrice,
            LocalDateTime closedAt
    ) {
        BigDecimal closedQuantity = min(requestedCloseQuantity, quantity);
        BigDecimal closeRatio = closedQuantity.divide(quantity, 16, RoundingMode.HALF_UP);
        BigDecimal closedMargin = margin.multiply(closeRatio).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal realizedPnl = calculateRealizedPnl(closedQuantity, exitPrice);
        BigDecimal profitRate = calculateProfitRate(realizedPnl, closedMargin);
        boolean fullyClosed = closedQuantity.compareTo(quantity) == 0;

        this.realizedPnl = accumulatedRealizedPnl().add(realizedPnl).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        this.profitRate = profitRate;

        if (fullyClosed) {
            this.exitPrice = exitPrice.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
            this.status = PositionStatus.CLOSED;
            this.closedAt = closedAt;
            return new PositionCloseResult(closedQuantity, closedMargin, realizedPnl, profitRate, true);
        }

        quantity = quantity.subtract(closedQuantity).setScale(QUANTITY_SCALE, RoundingMode.DOWN);
        margin = margin.subtract(closedMargin).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        liquidationPrice = calculateLiquidationPrice(side, entryPrice, quantity, margin);
        return new PositionCloseResult(closedQuantity, closedMargin, realizedPnl, profitRate, false);
    }

    public boolean shouldLiquidate(Candle candle) {
        if (side == PositionSide.LONG) {
            return candle.getLowPrice().compareTo(liquidationPrice) <= 0;
        }
        return candle.getHighPrice().compareTo(liquidationPrice) >= 0;
    }

    public void liquidate(LocalDateTime liquidatedAt) {
        BigDecimal liquidationPnl = margin.negate().setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        exitPrice = liquidationPrice;
        realizedPnl = accumulatedRealizedPnl().add(liquidationPnl).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        profitRate = calculateProfitRate(liquidationPnl, margin);
        status = PositionStatus.LIQUIDATED;
        closedAt = liquidatedAt;
    }

    private BigDecimal calculateRealizedPnl(BigDecimal closedQuantity, BigDecimal exitPrice) {
        if (side == PositionSide.LONG) {
            return exitPrice.subtract(entryPrice)
                    .multiply(closedQuantity)
                    .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        }
        return entryPrice.subtract(exitPrice)
                .multiply(closedQuantity)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateProfitRate(BigDecimal realizedPnl, BigDecimal closedMargin) {
        return realizedPnl.divide(closedMargin, 8, RoundingMode.HALF_UP)
                .multiply(PERCENT)
                .setScale(PROFIT_RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal accumulatedRealizedPnl() {
        if (realizedPnl == null) {
            return ZERO;
        }
        return realizedPnl;
    }

    private static BigDecimal min(BigDecimal left, BigDecimal right) {
        if (left.compareTo(right) <= 0) {
            return left;
        }
        return right;
    }

    private static BigDecimal calculateLiquidationPrice(
            PositionSide side,
            BigDecimal entryPrice,
            BigDecimal quantity,
            BigDecimal margin
    ) {
        BigDecimal priceDistance = margin.divide(quantity, 16, RoundingMode.HALF_UP);
        if (side == PositionSide.LONG) {
            return entryPrice.subtract(priceDistance)
                    .setScale(PRICE_SCALE, RoundingMode.HALF_UP);
        }
        return entryPrice.add(priceDistance)
                .setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }
}
