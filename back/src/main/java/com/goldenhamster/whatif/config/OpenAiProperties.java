package com.goldenhamster.whatif.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "openai")
public record OpenAiProperties(
        String baseUrl,
        String apiKey,
        String model,
        Boolean store,
        Duration connectTimeout,
        Duration readTimeout
) {

    public OpenAiProperties {
        if (!StringUtils.hasText(baseUrl)) {
            baseUrl = "https://api.openai.com";
        }
        if (!StringUtils.hasText(model)) {
            model = "gpt-5-mini";
        }
        if (store == null) {
            store = true;
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(10);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(120);
        }
    }
}
