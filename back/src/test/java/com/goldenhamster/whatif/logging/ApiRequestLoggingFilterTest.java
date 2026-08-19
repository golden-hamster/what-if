package com.goldenhamster.whatif.logging;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class ApiRequestLoggingFilterTest {

    private final ApiRequestLoggingFilter filter = new ApiRequestLoggingFilter();

    @Test
    void 요청_id가_있으면_재사용하고_응답_header에_담는다() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/simulations/1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader(ApiRequestLoggingFilter.REQUEST_ID_HEADER, "request-1");
        FilterChain chain = (servletRequest, servletResponse) ->
                assertThat(MDC.get(ApiRequestLoggingFilter.MDC_REQUEST_ID)).isEqualTo("request-1");

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(ApiRequestLoggingFilter.REQUEST_ID_HEADER)).isEqualTo("request-1");
        assertThat(MDC.get(ApiRequestLoggingFilter.MDC_REQUEST_ID)).isNull();
    }

    @Test
    void 요청_id가_없으면_생성하고_응답_header에_담는다() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/orders/market");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) ->
                assertThat(MDC.get(ApiRequestLoggingFilter.MDC_REQUEST_ID)).isNotBlank();

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(ApiRequestLoggingFilter.REQUEST_ID_HEADER)).isNotBlank();
        assertThat(MDC.get(ApiRequestLoggingFilter.MDC_REQUEST_ID)).isNull();
    }

    @Test
    void api가_아닌_요청은_filter를_적용하지_않는다() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) ->
                assertThat(MDC.get(ApiRequestLoggingFilter.MDC_REQUEST_ID)).isNull();

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(ApiRequestLoggingFilter.REQUEST_ID_HEADER)).isNull();
    }
}
