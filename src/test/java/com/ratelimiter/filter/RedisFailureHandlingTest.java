package com.ratelimiter.filter;

import com.ratelimiter.config.RedisFailureProperties;
import com.ratelimiter.config.RedisFailureStrategy;
import com.ratelimiter.config.SlidingWindowProperties;
import com.ratelimiter.config.TokenBucketProperties;
import com.ratelimiter.metrics.RateLimiterMetrics;
import com.ratelimiter.redis.RedisSlidingWindowService;
import com.ratelimiter.redis.RedisTokenBucketService;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.RedisConnectionFailureException;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RedisFailureHandlingTest {

    @Test
    void tokenBucketShouldAllowRequestWhenFailOpen()
            throws Exception {

        RedisTokenBucketService redisService =
                mock(RedisTokenBucketService.class);

        when(redisService.allowRequest(
                anyString(), anyDouble(), anyDouble(), anyLong()))
                .thenThrow(new RedisConnectionFailureException(
                        "Redis unavailable"));

        TokenBucketProperties tokenProperties =
                new TokenBucketProperties();

        tokenProperties.setCapacity(10);
        tokenProperties.setRefillRatePerSecond(1.0);

        RedisFailureProperties failureProperties =
                new RedisFailureProperties();

        failureProperties.setFailureStrategy(
                RedisFailureStrategy.FAIL_OPEN);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        ClientIpResolver clientIpResolver =
                mock(ClientIpResolver.class);

        when(clientIpResolver.resolve(any()))
                .thenReturn("203.0.113.10");

        RateLimitFilter filter = new RateLimitFilter(
                redisService,
                tokenProperties,
                failureProperties,
                clientIpResolver,
                metrics);

        AtomicBoolean chainCalled = new AtomicBoolean(false);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                createRequest("/api/hello"),
                response,
                successfulChain(chainCalled));

        assertTrue(chainCalled.get());
        assertEquals(200, response.getStatus());

        assertEquals(1.0,
                registry.get("rate.limiter.redis.failures")
                        .tag("algorithm", "token_bucket")
                        .counter()
                        .count());
    }

    @Test
    void tokenBucketShouldReturn503WhenFailClosed()
            throws Exception {

        RedisTokenBucketService redisService =
                mock(RedisTokenBucketService.class);

        when(redisService.allowRequest(
                anyString(), anyDouble(), anyDouble(), anyLong()))
                .thenThrow(new RedisConnectionFailureException(
                        "Redis unavailable"));

        TokenBucketProperties tokenProperties =
                new TokenBucketProperties();

        tokenProperties.setCapacity(10);
        tokenProperties.setRefillRatePerSecond(1.0);

        RedisFailureProperties failureProperties =
                new RedisFailureProperties();

        failureProperties.setFailureStrategy(
                RedisFailureStrategy.FAIL_CLOSED);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        ClientIpResolver clientIpResolver =
                mock(ClientIpResolver.class);

        when(clientIpResolver.resolve(any()))
                .thenReturn("203.0.113.10");

        RateLimitFilter filter = new RateLimitFilter(
                redisService,
                tokenProperties,
                failureProperties,
                clientIpResolver,
                metrics);

        AtomicBoolean chainCalled = new AtomicBoolean(false);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                createRequest("/api/hello"),
                response,
                successfulChain(chainCalled));

        assertFalse(chainCalled.get());
        assertEquals(503, response.getStatus());

        assertTrue(response.getContentAsString()
                .contains("Service Unavailable"));

        assertEquals(1.0,
                registry.get("rate.limiter.redis.failures")
                        .tag("algorithm", "token_bucket")
                        .counter()
                        .count());
    }

    @Test
    void slidingWindowShouldAllowRequestWhenFailOpen()
            throws Exception {

        RedisSlidingWindowService redisService =
                mock(RedisSlidingWindowService.class);

        when(redisService.allowRequest(
                anyString(), anyInt(), anyLong()))
                .thenThrow(new RedisConnectionFailureException(
                        "Redis unavailable"));

        SlidingWindowProperties windowProperties =
                new SlidingWindowProperties();

        windowProperties.setMaxRequests(5);
        windowProperties.setWindowMs(60000);

        RedisFailureProperties failureProperties =
                new RedisFailureProperties();

        failureProperties.setFailureStrategy(
                RedisFailureStrategy.FAIL_OPEN);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        ClientIpResolver clientIpResolver =
                mock(ClientIpResolver.class);

        when(clientIpResolver.resolve(any()))
                .thenReturn("203.0.113.10");

        SlidingWindowRateLimitFilter filter =
                new SlidingWindowRateLimitFilter(
                        redisService,
                        windowProperties,
                        failureProperties,
                        clientIpResolver,
                        metrics);

        AtomicBoolean chainCalled = new AtomicBoolean(false);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                createRequest("/api/sliding-window/hello"),
                response,
                successfulChain(chainCalled));

        assertTrue(chainCalled.get());
        assertEquals(200, response.getStatus());

        assertEquals(1.0,
                registry.get("rate.limiter.redis.failures")
                        .tag("algorithm", "sliding_window")
                        .counter()
                        .count());
    }

    @Test
    void slidingWindowShouldReturn503WhenFailClosed()
            throws Exception {

        RedisSlidingWindowService redisService =
                mock(RedisSlidingWindowService.class);

        when(redisService.allowRequest(
                anyString(), anyInt(), anyLong()))
                .thenThrow(new RedisConnectionFailureException(
                        "Redis unavailable"));

        SlidingWindowProperties windowProperties =
                new SlidingWindowProperties();

        windowProperties.setMaxRequests(5);
        windowProperties.setWindowMs(60000);

        RedisFailureProperties failureProperties =
                new RedisFailureProperties();

        failureProperties.setFailureStrategy(
                RedisFailureStrategy.FAIL_CLOSED);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        ClientIpResolver clientIpResolver =
                mock(ClientIpResolver.class);

        when(clientIpResolver.resolve(any()))
                .thenReturn("203.0.113.10");

        SlidingWindowRateLimitFilter filter =
                new SlidingWindowRateLimitFilter(
                        redisService,
                        windowProperties,
                        failureProperties,
                        clientIpResolver,
                        metrics);

        AtomicBoolean chainCalled = new AtomicBoolean(false);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                createRequest("/api/sliding-window/hello"),
                response,
                successfulChain(chainCalled));

        assertFalse(chainCalled.get());
        assertEquals(503, response.getStatus());

        assertTrue(response.getContentAsString()
                .contains("Service Unavailable"));

        assertEquals(1.0,
                registry.get("rate.limiter.redis.failures")
                        .tag("algorithm", "sliding_window")
                        .counter()
                        .count());
    }

    private MockHttpServletRequest createRequest(String uri) {

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        request.setRequestURI(uri);
        request.setRemoteAddr("127.0.0.1");

        return request;
    }

    private FilterChain successfulChain(
            AtomicBoolean chainCalled) {

        return (request, response) -> {
            chainCalled.set(true);

            ((HttpServletResponse) response).setStatus(200);
        };
    }
}