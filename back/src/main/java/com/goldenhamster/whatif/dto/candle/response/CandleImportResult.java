package com.goldenhamster.whatif.dto.candle.response;

import java.time.LocalDateTime;

public record CandleImportResult(
        int processedFileCount,
        long processedRowCount,
        long savedRowCount,
        long skippedRowCount,
        LocalDateTime minOpenTime,
        LocalDateTime maxOpenTime
) {
}
