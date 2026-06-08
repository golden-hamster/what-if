package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.simulation.response.SimulationStreamResponse;
import java.time.LocalDateTime;

record SimulationStreamBatch(
        SimulationStreamResponse response,
        LocalDateTime lastOpenTime
) {
}
