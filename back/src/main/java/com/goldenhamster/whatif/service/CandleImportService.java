package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.client.binance.BinanceKline;
import com.goldenhamster.whatif.client.binance.BinanceKlineParser;
import com.goldenhamster.whatif.dto.candle.request.CandleImportCommand;
import com.goldenhamster.whatif.dto.candle.response.CandleImportResult;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.exception.candle.InvalidCandleDataException;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CandleImportService {

    private static final String ZIP_EXTENSION = ".zip";
    private static final String INSERT_CANDLE_SQL = """
            INSERT INTO candles (
                asset_id,
                timeframe,
                open_time,
                close_time,
                open_price,
                high_price,
                low_price,
                close_price,
                volume,
                trade_amount
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final AssetRepository assetRepository;
    private final CandleRepository candleRepository;
    private final BinanceKlineParser binanceKlineParser;
    private final JdbcTemplate jdbcTemplate;

    public CandleImportResult importFromDirectory(CandleImportCommand command) {
        validateCommand(command);

        Asset asset = assetRepository.findBySymbol(command.assetSymbol())
                .orElseGet(() -> assetRepository.save(Asset.create(command.assetSymbol(), command.assetName())));
        CandleImportAccumulator accumulator = new CandleImportAccumulator();

        for (Path zipPath : findZipFiles(command.dataPath())) {
            importZip(zipPath, asset, command, accumulator);
            accumulator.increaseProcessedFileCount();
        }

        return accumulator.toResult();
    }

    private void importZip(
            Path zipPath,
            Asset asset,
            CandleImportCommand command,
            CandleImportAccumulator accumulator
    ) {
        log.info(
                "캔들 데이터 import 시작 sourceSymbol={} timeframe={} file={}",
                command.sourceSymbol(),
                command.timeframe(),
                zipPath.getFileName()
        );

        List<BinanceKline> batch = new ArrayList<>(command.batchSize());
        try (ZipFile zipFile = new ZipFile(zipPath.toFile())) {
            List<? extends ZipEntry> entries = zipFile.stream()
                    .filter(entry -> !entry.isDirectory())
                    .sorted(Comparator.comparing(ZipEntry::getName))
                    .toList();

            for (ZipEntry entry : entries) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        zipFile.getInputStream(entry),
                        StandardCharsets.UTF_8
                ))) {
                    String row;
                    while ((row = reader.readLine()) != null) {
                        if (row.isBlank()) {
                            continue;
                        }
                        BinanceKline kline = binanceKlineParser.parse(row);
                        batch.add(kline);
                        accumulator.recordProcessed(kline.openTime());

                        if (batch.size() >= command.batchSize()) {
                            saveBatch(asset, command.timeframe(), batch, accumulator);
                            batch.clear();
                        }
                    }
                }
            }

            saveBatch(asset, command.timeframe(), batch, accumulator);
        } catch (IOException exception) {
            throw new InvalidCandleDataException("캔들 데이터 파일을 읽을 수 없습니다: " + zipPath.getFileName(), exception);
        }
    }

    private void saveBatch(
            Asset asset,
            String timeframe,
            List<BinanceKline> batch,
            CandleImportAccumulator accumulator
    ) {
        if (batch.isEmpty()) {
            return;
        }

        Set<LocalDateTime> openTimes = new HashSet<>();
        for (BinanceKline kline : batch) {
            openTimes.add(kline.openTime());
        }

        Set<LocalDateTime> existingOpenTimes = candleRepository.findExistingOpenTimes(asset, timeframe, openTimes);
        Set<LocalDateTime> pendingOpenTimes = new HashSet<>();
        List<Candle> candles = new ArrayList<>();

        for (BinanceKline kline : batch) {
            if (existingOpenTimes.contains(kline.openTime()) || !pendingOpenTimes.add(kline.openTime())) {
                accumulator.increaseSkippedRowCount();
                continue;
            }

            candles.add(Candle.create(
                    asset,
                    timeframe,
                    kline.openTime(),
                    kline.closeTime(),
                    kline.openPrice(),
                    kline.highPrice(),
                    kline.lowPrice(),
                    kline.closePrice(),
                    kline.volume(),
                    kline.quoteAssetVolume()
            ));
        }

        insertCandles(candles, asset.getId());
        accumulator.increaseSavedRowCount(candles.size());
    }

    private void insertCandles(List<Candle> candles, Long assetId) {
        if (candles.isEmpty()) {
            return;
        }

        jdbcTemplate.batchUpdate(
                INSERT_CANDLE_SQL,
                candles,
                candles.size(),
                (statement, candle) -> {
                    statement.setLong(1, assetId);
                    statement.setString(2, candle.getTimeframe());
                    statement.setObject(3, candle.getOpenTime());
                    statement.setObject(4, candle.getCloseTime());
                    statement.setBigDecimal(5, candle.getOpenPrice());
                    statement.setBigDecimal(6, candle.getHighPrice());
                    statement.setBigDecimal(7, candle.getLowPrice());
                    statement.setBigDecimal(8, candle.getClosePrice());
                    statement.setBigDecimal(9, candle.getVolume());
                    statement.setBigDecimal(10, candle.getTradeAmount());
                }
        );
    }

    private List<Path> findZipFiles(Path dataPath) {
        try (Stream<Path> paths = Files.list(dataPath)) {
            return paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(ZIP_EXTENSION))
                    .sorted()
                    .toList();
        } catch (IOException exception) {
            throw new InvalidCandleDataException("캔들 데이터 디렉토리를 읽을 수 없습니다: " + dataPath, exception);
        }
    }

    private void validateCommand(CandleImportCommand command) {
        if (command.batchSize() < 1) {
            throw new InvalidCandleDataException("캔들 import batchSize는 1 이상이어야 합니다.");
        }
        if (!Files.isDirectory(command.dataPath())) {
            throw new InvalidCandleDataException("캔들 데이터 경로가 디렉토리가 아닙니다: " + command.dataPath());
        }
    }

    private static class CandleImportAccumulator {

        private int processedFileCount;
        private long processedRowCount;
        private long savedRowCount;
        private long skippedRowCount;
        private LocalDateTime minOpenTime;
        private LocalDateTime maxOpenTime;

        private void increaseProcessedFileCount() {
            processedFileCount++;
        }

        private void recordProcessed(LocalDateTime openTime) {
            processedRowCount++;
            if (minOpenTime == null || openTime.isBefore(minOpenTime)) {
                minOpenTime = openTime;
            }
            if (maxOpenTime == null || openTime.isAfter(maxOpenTime)) {
                maxOpenTime = openTime;
            }
        }

        private void increaseSavedRowCount(long count) {
            savedRowCount += count;
        }

        private void increaseSkippedRowCount() {
            skippedRowCount++;
        }

        private CandleImportResult toResult() {
            return new CandleImportResult(
                    processedFileCount,
                    processedRowCount,
                    savedRowCount,
                    skippedRowCount,
                    minOpenTime,
                    maxOpenTime
            );
        }
    }
}
