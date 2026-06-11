package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Order;
import java.util.List;

public record SimulationTradingResponse(
        SimulationTradingAccountResponse account,
        SimulationTradingPositionResponse position,
        List<SimulationTradingOrderResponse> orders
) {

    public static SimulationTradingResponse of(
            Account account,
            SimulationTradingPositionResponse position,
            List<Order> orders
    ) {
        return new SimulationTradingResponse(
                SimulationTradingAccountResponse.from(account),
                position,
                orders.stream()
                        .map(SimulationTradingOrderResponse::from)
                        .toList()
        );
    }
}
