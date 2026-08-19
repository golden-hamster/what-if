package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.dto.candle.request.CandleImportCommand;
import com.goldenhamster.whatif.dto.candle.response.CandleImportResult;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class CandleImportServiceIntegrationTest {

    @Autowired
    private CandleImportService candleImportService;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @TempDir
    private Path tempDir;

    @Test
    void zip_csv를_import하고_BTC_asset이_없으면_생성한다() throws IOException {
        writeZip(
                "BTCUSDT-1m-2021-01.zip",
                List.of(
                        "1609459200000,28923.63000000,28961.66000000,28913.12000000,28961.66000000,"
                                + "27.70000000,1609459259999,801000.00000000,100,10.00000000,300000.00000000,0",
                        "1609459260000,28961.67000000,29017.50000000,28961.01000000,29009.91000000,"
                                + "58.47750100,1609459319999,1695800.00000000,150,20.00000000,580000.00000000,0"
                )
        );

        CandleImportResult result = candleImportService.importFromDirectory(new CandleImportCommand(
                tempDir,
                "BTC",
                "Bitcoin",
                "BTCUSDT",
                "1m",
                100
        ));

        Asset asset = assetRepository.findBySymbol("BTC").orElseThrow();
        List<Candle> candles = candleRepository.findCandlesByOpenTimeBetween(
                "BTC",
                "1m",
                LocalDateTime.of(2021, 1, 1, 0, 0),
                LocalDateTime.of(2021, 1, 1, 0, 1)
        );

        assertThat(asset.getName()).isEqualTo("Bitcoin");
        assertThat(result.processedFileCount()).isEqualTo(1);
        assertThat(result.processedRowCount()).isEqualTo(2);
        assertThat(result.savedRowCount()).isEqualTo(2);
        assertThat(result.skippedRowCount()).isZero();
        assertThat(result.minOpenTime()).isEqualTo(LocalDateTime.of(2021, 1, 1, 0, 0));
        assertThat(result.maxOpenTime()).isEqualTo(LocalDateTime.of(2021, 1, 1, 0, 1));
        assertThat(candles).hasSize(2);
        assertThat(candles.get(0).getClosePrice()).isEqualByComparingTo("28961.66000000");
        assertThat(candles.get(0).getTradeAmount()).isEqualByComparingTo("801000.00000000");
    }

    @Test
    void 같은_zip을_다시_import해도_중복_저장하지_않는다() throws IOException {
        writeZip(
                "BTCUSDT-1m-2026-05.zip",
                List.of(
                        "1777593600000000,76346.58000000,76396.19000000,76320.42000000,76381.58000000,"
                                + "112.20956000,1777593659999999,8569201.01024460,3567,99.33187000,7585834.62020410,0"
                )
        );
        CandleImportCommand command = new CandleImportCommand(tempDir, "BTC", "Bitcoin", "BTCUSDT", "1m", 100);

        candleImportService.importFromDirectory(command);
        CandleImportResult secondResult = candleImportService.importFromDirectory(command);

        assertThat(candleRepository.count()).isEqualTo(1);
        assertThat(secondResult.processedRowCount()).isEqualTo(1);
        assertThat(secondResult.savedRowCount()).isZero();
        assertThat(secondResult.skippedRowCount()).isEqualTo(1);
        assertThat(secondResult.minOpenTime()).isEqualTo(LocalDateTime.of(2026, 5, 1, 0, 0));
        assertThat(secondResult.maxOpenTime()).isEqualTo(LocalDateTime.of(2026, 5, 1, 0, 0));
    }

    private void writeZip(String zipName, List<String> rows) throws IOException {
        Path zipPath = tempDir.resolve(zipName);
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zipOutputStream.putNextEntry(new ZipEntry(zipName.replace(".zip", ".csv")));
            zipOutputStream.write(String.join(System.lineSeparator(), rows).getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
        }
    }
}
