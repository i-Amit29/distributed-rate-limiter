package com.ratelimiter.metrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RateLimiterMetricsTest {

    @Test
    void shouldRecordTokenBucketAllowedRequests() {

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        metrics.recordTokenBucketAllowed();
        metrics.recordTokenBucketAllowed();

        double count = registry.get("rate.limiter.requests")
                .tag("algorithm", "token_bucket")
                .tag("outcome", "allowed")
                .counter()
                .count();

        assertEquals(2.0, count);
    }

    @Test
    void shouldRecordTokenBucketRejectedRequests() {

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        metrics.recordTokenBucketRejected();

        double count = registry.get("rate.limiter.requests")
                .tag("algorithm", "token_bucket")
                .tag("outcome", "rejected")
                .counter()
                .count();

        assertEquals(1.0, count);
    }

    @Test
    void shouldRecordSlidingWindowAllowedRequests() {

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        metrics.recordSlidingWindowAllowed();

        double count = registry.get("rate.limiter.requests")
                .tag("algorithm", "sliding_window")
                .tag("outcome", "allowed")
                .counter()
                .count();

        assertEquals(1.0, count);
    }

    @Test
    void shouldRecordSlidingWindowRejectedRequests() {

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimiterMetrics metrics = new RateLimiterMetrics(registry);

        metrics.recordSlidingWindowRejected();
        metrics.recordSlidingWindowRejected();

        double count = registry.get("rate.limiter.requests")
                .tag("algorithm", "sliding_window")
                .tag("outcome", "rejected")
                .counter()
                .count();

        assertEquals(2.0, count);
    }
}