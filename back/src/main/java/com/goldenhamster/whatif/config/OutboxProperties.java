package com.goldenhamster.whatif.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "outbox")
public record OutboxProperties(
        Integer batchSize,
        Integer maxRetryCount,
        Duration retryDelay,
        Duration processingTimeout
) {

    public OutboxProperties {
        if (batchSize == null || batchSize < 1) {
            batchSize = 10;
        }
        if (maxRetryCount == null || maxRetryCount < 1) {
            maxRetryCount = 3;
        }
        if (retryDelay == null || retryDelay.isNegative()) {
            retryDelay = Duration.ofSeconds(5);
        }
        if (processingTimeout == null || processingTimeout.isNegative() || processingTimeout.isZero()) {
            processingTimeout = Duration.ofMinutes(5);
        }
    }
}
