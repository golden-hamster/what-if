package com.goldenhamster.whatif.dto.candle.request;

import java.nio.file.Path;

public record CandleImportCommand(
        Path dataPath,
        String assetSymbol,
        String assetName,
        String sourceSymbol,
        String timeframe,
        int batchSize
) {
}
