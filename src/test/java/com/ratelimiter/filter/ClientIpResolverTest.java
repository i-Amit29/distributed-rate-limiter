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
        return createResolver(false);
    }

    private ClientIpResolver createResolver(
            boolean trustVercelProxyHeaders) {

        TrustedProxyProperties properties =
                new TrustedProxyProperties();

        properties.setTrustedProxies(
                List.of("127.0.0.1", "::1")
        );

        properties.setTrustVercelProxyHeaders(
                trustVercelProxyHeaders
        );

        return new ClientIpResolver(properties);
    }

    @Test
    void shouldUseRealClientIpWhenRequestComesFromTrustedProxy() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP"))
                .thenReturn("203.0.113.10");

        assertEquals(
                "203.0.113.10",
                createResolver().resolve(request)
        );
    }

    @Test
    void shouldIgnoreForwardedIpWhenRequestComesFromUntrustedPeer() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("198.51.100.20");
        when(request.getHeader("X-Real-IP"))
                .thenReturn("203.0.113.10");

        assertEquals(
                "198.51.100.20",
                createResolver().resolve(request)
        );
    }

    @Test
    void shouldFallbackWhenForwardedIpIsMissing() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP")).thenReturn(null);

        assertEquals(
                "127.0.0.1",
                createResolver().resolve(request)
        );
    }

    @Test
    void shouldFallbackWhenForwardedIpIsInvalid() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP"))
                .thenReturn("not-an-ip");

        assertEquals(
                "127.0.0.1",
                createResolver().resolve(request)
        );
    }

    @Test
    void shouldAcceptValidIpv6ClientAddress() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        when(request.getHeader("X-Real-IP"))
                .thenReturn("2001:db8::1");

        assertEquals(
                "2001:db8::1",
                createResolver().resolve(request)
        );
    }

    // New Vercel-specific tests

    @Test
    void shouldUseVercelClientIpWhenVercelModeIsEnabled() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("10.0.0.5");
        when(request.getHeader("X-Real-IP"))
                .thenReturn("203.0.113.25");

        assertEquals(
                "203.0.113.25",
                createResolver(true).resolve(request)
        );
    }

    @Test
    void shouldFallbackWhenVercelClientIpIsMissing() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("10.0.0.5");
        when(request.getHeader("X-Real-IP")).thenReturn(null);

        assertEquals(
                "10.0.0.5",
                createResolver(true).resolve(request)
        );
    }

    @Test
    void shouldFallbackWhenVercelClientIpIsInvalid() {

        HttpServletRequest request =
                mock(HttpServletRequest.class);

        when(request.getRemoteAddr()).thenReturn("10.0.0.5");
        when(request.getHeader("X-Real-IP"))
                .thenReturn("invalid-address");

        assertEquals(
                "10.0.0.5",
                createResolver(true).resolve(request)
        );
    }
}
