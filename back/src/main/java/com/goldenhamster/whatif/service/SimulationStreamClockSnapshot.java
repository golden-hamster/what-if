package com.goldenhamster.whatif.service;

import java.time.LocalDateTime;
import java.util.Optional;

record SimulationStreamClockSnapshot(
        LocalDateTime currentTime,
        Optional<LocalDateTime> nextCandleAvailableTime
) {
}
