package com.cloudlith.common;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebRequestInfoTest {

    @AfterEach
    void reset() {
        RequestContextHolder.resetRequestAttributes();
        WebRequestInfo.configureTrustedProxies(List.of());
    }

    @Test
    void ignoresForwardedHeaderByDefault() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("X-Forwarded-For", "1.2.3.4");
        bind(request);

        assertEquals("10.0.0.5", WebRequestInfo.clientIp());
    }

    @Test
    void parsesForwardedChainOnlyFromTrustedProxy() {
        WebRequestInfo.configureTrustedProxies(List.of("10.0.0.1"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.1");
        bind(request);

        assertEquals("203.0.113.9", WebRequestInfo.clientIp());
    }

    @Test
    void truncatesOversizedClientIp() {
        WebRequestInfo.configureTrustedProxies(List.of("10.0.0.1"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "a".repeat(200));
        bind(request);

        assertEquals(64, WebRequestInfo.clientIp().length());
    }

    private void bind(MockHttpServletRequest request) {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
