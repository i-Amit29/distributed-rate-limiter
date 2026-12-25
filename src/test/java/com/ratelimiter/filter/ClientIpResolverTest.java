package com.ratelimiter.filter;

import com.ratelimiter.config.TrustedProxyProperties;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClientIpResolverTest {

    private ClientIpResolver createResolver() {
        TrustedProxyProperties properties = new TrustedProxyProperties();

        properties.setTrustedProxies(
                List.of("127.0.0.1", "::1")
        );

        return new ClientIpResolver(properties);
    }

    @Test
    void shouldUseRealClientIpWhenRequestComesFromTrustedProxy() {

        HttpServletRequest request = mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP")).thenReturn("203.0.113.10");

        ClientIpResolver resolver = createResolver();

        String result = resolver.resolve(request);

        assertEquals("203.0.113.10", result);
    }

    @Test
    void shouldIgnoreForwardedIpWhenRequestComesFromUntrustedPeer() {

        HttpServletRequest request = mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("198.51.100.20");
        when(request.getHeader("X-Real-IP")).thenReturn("203.0.113.10");

        ClientIpResolver resolver = createResolver();

        String result = resolver.resolve(request);

        assertEquals("198.51.100.20", result);
    }

    @Test
    void shouldFallbackWhenForwardedIpIsMissing() {

        HttpServletRequest request = mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP")).thenReturn(null);

        ClientIpResolver resolver = createResolver();

        String result = resolver.resolve(request);

        assertEquals("127.0.0.1", result);
    }

    @Test
    void shouldFallbackWhenForwardedIpIsInvalid() {

        HttpServletRequest request = mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP")).thenReturn("not-an-ip");

        ClientIpResolver resolver = createResolver();

        String result = resolver.resolve(request);

        assertEquals("127.0.0.1", result);
    }

    @Test
    void shouldAcceptValidIpv6ClientAddress() {

        HttpServletRequest request = mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP")).thenReturn("2001:db8::1");

        ClientIpResolver resolver = createResolver();

        String result = resolver.resolve(request);

        assertEquals("2001:db8::1", result);
    }
}