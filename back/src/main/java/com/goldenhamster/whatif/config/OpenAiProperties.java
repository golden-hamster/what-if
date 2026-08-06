package com.goldenhamster.whatif.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "openai")
public record OpenAiProperties(
        String baseUrl,
        String apiKey,
        String model,
        Boolean store,
        List<String> vectorStoreIds,
        Integer fileSearchMaxResults,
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
        vectorStoreIds = vectorStoreIds == null
                ? List.of()
                : vectorStoreIds.stream().filter(StringUtils::hasText).map(String::trim).toList();
        if (fileSearchMaxResults == null) {
            fileSearchMaxResults = 8;
        }
        if (fileSearchMaxResults < 1 || fileSearchMaxResults > 50) {
            throw new IllegalArgumentException("openai.file-search-max-results는 1 이상 50 이하여야 합니다.");
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(10);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(120);
        }
    }
}
