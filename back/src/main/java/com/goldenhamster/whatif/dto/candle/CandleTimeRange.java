package com.goldenhamster.whatif.dto.candle;

import java.time.LocalDateTime;

public record CandleTimeRange(
        LocalDateTime startTime,
        LocalDateTime endTime
) {
}
