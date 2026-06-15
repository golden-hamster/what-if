package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import java.util.List;

public record SimulationDetailResponse(
        SimulationDetailSimulationResponse simulation,
        SimulationStatsSummaryResponse stats,
        List<SimulationOrderHistoryResponse> orders,
        List<SimulationPositionHistoryResponse> positions
) {

    public static SimulationDetailResponse of(
            Simulation simulation,
            SimulationStats stats,
            List<Order> orders,
            List<Position> positions
    ) {
        return new SimulationDetailResponse(
                SimulationDetailSimulationResponse.from(simulation),
                SimulationStatsSummaryResponse.from(stats),
                orders.stream()
                        .map(SimulationOrderHistoryResponse::from)
                        .toList(),
                positions.stream()
                        .map(SimulationPositionHistoryResponse::from)
                        .toList()
        );
    }
}
