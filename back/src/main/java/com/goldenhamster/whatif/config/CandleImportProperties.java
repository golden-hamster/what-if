package com.goldenhamster.whatif.config;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "candle-import")
public record CandleImportProperties(
        boolean enabled,
        Path dataPath
) {
}
