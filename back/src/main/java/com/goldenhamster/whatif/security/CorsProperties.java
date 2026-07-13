package com.goldenhamster.whatif.security;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "cors")
public record CorsProperties(
        String allowedOrigins
) {

    private static final String DEFAULT_ALLOWED_ORIGINS = "http://127.0.0.1:5173,http://localhost:5173";

    public CorsProperties {
        if (!StringUtils.hasText(allowedOrigins)) {
            allowedOrigins = DEFAULT_ALLOWED_ORIGINS;
        }
    }

    public List<String> allowedOriginPatterns() {
        return Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList();
    }
}
