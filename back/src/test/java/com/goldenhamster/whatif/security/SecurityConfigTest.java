package com.goldenhamster.whatif.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.support.TestTags;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class SecurityConfigTest {

    @Test
    void cors_preflight에서_Idempotency_Key_header를_허용한다() {
        SecurityConfig securityConfig = new SecurityConfig(null, null, null);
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
}
