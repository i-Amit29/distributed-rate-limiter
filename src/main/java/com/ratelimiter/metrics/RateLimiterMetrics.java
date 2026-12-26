package com.ratelimiter.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.stereotype.Component;

@Component
public class RateLimiterMetrics {

    private final Counter tokenBucketAllowed;
    private final Counter tokenBucketRejected;

    private final Counter slidingWindowAllowed;
    private final Counter slidingWindowRejected;

    public RateLimiterMetrics(MeterRegistry meterRegistry) {

        tokenBucketAllowed = createCounter(
                meterRegistry, "token_bucket", "allowed");

        tokenBucketRejected = createCounter(
                meterRegistry, "token_bucket", "rejected");

        slidingWindowAllowed = createCounter(
                meterRegistry, "sliding_window", "allowed");

        slidingWindowRejected = createCounter(
                meterRegistry, "sliding_window", "rejected");
    }

    private Counter createCounter(
            MeterRegistry meterRegistry,
            String algorithm,
            String outcome) {

        return Counter.builder("rate.limiter.requests")
                .description("Total requests processed by the rate limiter")
                .tag("algorithm", algorithm)
                .tag("outcome", outcome)
                .register(meterRegistry);
    }

    public void recordTokenBucketAllowed() {
        tokenBucketAllowed.increment();
    }

    public void recordTokenBucketRejected() {
        tokenBucketRejected.increment();
    }

    public void recordSlidingWindowAllowed() {
        slidingWindowAllowed.increment();
    }

    public void recordSlidingWindowRejected() {
        slidingWindowRejected.increment();
    }
}