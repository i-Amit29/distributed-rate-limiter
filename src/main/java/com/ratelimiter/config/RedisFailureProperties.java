package com.ratelimiter.config;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@Validated
@ConfigurationProperties(prefix = "rate-limiter.redis")
public class RedisFailureProperties {

    @NotNull
    private RedisFailureStrategy failureStrategy =
            RedisFailureStrategy.FAIL_CLOSED;

    public RedisFailureStrategy getFailureStrategy() {
        return failureStrategy;
    }

    public void setFailureStrategy(
            RedisFailureStrategy failureStrategy) {
        this.failureStrategy = failureStrategy;
    }
}
