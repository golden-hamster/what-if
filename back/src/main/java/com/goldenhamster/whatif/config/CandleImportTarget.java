package com.goldenhamster.whatif.config;

import com.goldenhamster.whatif.exception.candle.InvalidCandleDataException;
import java.nio.file.Path;

record CandleImportTarget(
        String sourceSymbol,
        String assetSymbol,
        String assetName,
        String timeframe
) {

    private static final String QUOTE_SYMBOL = "USDT";

    static CandleImportTarget from(Path dataPath) {
        if (dataPath == null || dataPath.toString().isBlank()) {
            throw new InvalidCandleDataException("캔들 import dataPath가 필요합니다.");
        }

        Path timeframePath = dataPath.getFileName();
        Path sourceSymbolPath = dataPath.getParent() == null ? null : dataPath.getParent().getFileName();
        if (timeframePath == null || sourceSymbolPath == null) {
            throw new InvalidCandleDataException("캔들 데이터 경로는 .../{sourceSymbol}/{timeframe} 구조여야 합니다: " + dataPath);
        }

        String timeframe = timeframePath.toString();
        String sourceSymbol = sourceSymbolPath.toString();
        if (!sourceSymbol.endsWith(QUOTE_SYMBOL) || sourceSymbol.length() == QUOTE_SYMBOL.length()) {
            throw new InvalidCandleDataException(
                    "sourceSymbol은 " + QUOTE_SYMBOL + "로 끝나야 합니다. sourceSymbol=" + sourceSymbol
            );
        }

        String assetSymbol = sourceSymbol.substring(0, sourceSymbol.length() - QUOTE_SYMBOL.length());
        return new CandleImportTarget(sourceSymbol, assetSymbol, assetSymbol, timeframe);
    }
}
