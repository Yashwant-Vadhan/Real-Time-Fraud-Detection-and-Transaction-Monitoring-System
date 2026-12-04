package com.frauddetection.common.web;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @Test
    void acceptsValidIncomingRequestIdAndClearsMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER_NAME, "req-123_abc");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> observedMdc = new AtomicReference<>();

        FilterChain chain = (req, res) -> observedMdc.set(MDC.get(RequestIdFilter.MDC_KEY));
        filter.doFilter(request, response, chain);

        assertThat(observedMdc.get()).isEqualTo("req-123_abc");
        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo("req-123_abc");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void generatesUuidWhenHeaderMissingOrInvalid() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER_NAME, "bad\nheader");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> observedMdc = new AtomicReference<>();

        FilterChain chain = (req, res) -> observedMdc.set(MDC.get(RequestIdFilter.MDC_KEY));
        filter.doFilter(request, response, chain);

        assertThat(observedMdc.get()).isNotBlank().isNotEqualTo("bad\nheader");
        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo(observedMdc.get());
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }
}
