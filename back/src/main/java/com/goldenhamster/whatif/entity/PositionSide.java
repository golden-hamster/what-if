package com.goldenhamster.whatif.entity;

import java.util.Objects;

public enum PositionSide {
    LONG,
    SHORT;

    public static PositionSide from(OrderSide orderSide) {
        Objects.requireNonNull(orderSide, "orderSide must not be null");
        if (orderSide == OrderSide.BUY) {
            return LONG;
        }
        return SHORT;
    }
}
