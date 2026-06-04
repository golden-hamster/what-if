package com.goldenhamster.whatif.config;

import com.goldenhamster.whatif.dto.candle.request.CandleImportCommand;
import com.goldenhamster.whatif.dto.candle.response.CandleImportResult;
import com.goldenhamster.whatif.service.CandleImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CandleImportRunner implements ApplicationRunner {

    private static final int BATCH_SIZE = 10_000;

    private final CandleImportProperties candleImportProperties;
    private final CandleImportService candleImportService;

    @Override
    public void run(ApplicationArguments args) {
        if (!candleImportProperties.enabled()) {
            return;
        }

        CandleImportTarget target = CandleImportTarget.from(candleImportProperties.dataPath());
        CandleImportResult result = candleImportService.importFromDirectory(new CandleImportCommand(
                candleImportProperties.dataPath(),
                target.assetSymbol(),
                target.assetName(),
                target.sourceSymbol(),
                target.timeframe(),
                BATCH_SIZE
        ));

        log.info(
                "캔들 데이터 import 완료 processedFiles={} processedRows={} savedRows={} skippedRows={} minOpenTime={} maxOpenTime={}",
                result.processedFileCount(),
                result.processedRowCount(),
                result.savedRowCount(),
                result.skippedRowCount(),
                result.minOpenTime(),
                result.maxOpenTime()
        );
    }
}
