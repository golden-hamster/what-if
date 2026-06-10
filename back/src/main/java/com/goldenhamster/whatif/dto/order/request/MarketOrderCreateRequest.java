package com.goldenhamster.whatif.dto.order.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record MarketOrderCreateRequest(
        @NotBlank
        String side,

        @NotNull
        @DecimalMin("0.00000001")
        BigDecimal margin,

        @NotNull
        Integer leverage
) {
}
