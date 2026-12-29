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

    private final Counter tokenBucketRedisFailures;
    private final Counter slidingWindowRedisFailures;

    public RateLimiterMetrics(MeterRegistry meterRegistry) {

        tokenBucketAllowed = createCounter(
                meterRegistry, "rate.limiter.requests",
                "token_bucket", "allowed");

        tokenBucketRejected = createCounter(
                meterRegistry, "rate.limiter.requests",
                "token_bucket", "rejected");

        slidingWindowAllowed = createCounter(
                meterRegistry, "rate.limiter.requests",
                "sliding_window", "allowed");

        slidingWindowRejected = createCounter(
                meterRegistry, "rate.limiter.requests",
                "sliding_window", "rejected");

        tokenBucketRedisFailures = createCounter(
                meterRegistry, "rate.limiter.redis.failures",
                "token_bucket", null);

        slidingWindowRedisFailures = createCounter(
                meterRegistry, "rate.limiter.redis.failures",
                "sliding_window", null);
    }

    private Counter createCounter(
            MeterRegistry meterRegistry,
            String metricName,
            String algorithm,
            String outcome) {

        Counter.Builder builder = Counter.builder(metricName)
                .description("Rate limiter request and Redis failure metrics")
                .tag("algorithm", algorithm);

        if (outcome != null) {
            builder.tag("outcome", outcome);
        }

        return builder.register(meterRegistry);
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

    public void recordTokenBucketRedisFailure() {
        tokenBucketRedisFailures.increment();
    }

    public void recordSlidingWindowRedisFailure() {
        slidingWindowRedisFailures.increment();
    }
}