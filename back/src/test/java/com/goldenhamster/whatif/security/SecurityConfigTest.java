package com.goldenhamster.whatif.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SecurityConfigTest {

    @Test
    void cors_preflight에서_Idempotency_Key_header를_허용한다() {
        SecurityConfig securityConfig = new SecurityConfig(
                null,
                null,
                null,
                new CorsProperties("http://127.0.0.1:5173,http://localhost:5173")
        );
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/simulations/29/advance");
        CorsConfiguration configuration = securityConfig.corsConfigurationSource()
                .getCorsConfiguration(request);

        List<String> allowedHeaders = configuration.checkHeaders(List.of(
                "authorization",
                "content-type",
                "idempotency-key"
        ));

        assertThat(allowedHeaders).contains("idempotency-key");
    }

    @Test
    void configured_production_cors_origin_is_allowed() {
        SecurityConfig securityConfig = new SecurityConfig(
                null,
                null,
                null,
                new CorsProperties("https://whatif.vercel.app")
        );
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/simulations");
        CorsConfiguration configuration = securityConfig.corsConfigurationSource()
                .getCorsConfiguration(request);

        assertThat(configuration.checkOrigin("https://whatif.vercel.app"))
                .isEqualTo("https://whatif.vercel.app");
    }
}
