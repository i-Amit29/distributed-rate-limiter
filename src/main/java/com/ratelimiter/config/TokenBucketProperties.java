package com.ratelimiter.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@Validated
@ConfigurationProperties(prefix = "rate-limiter.token-bucket")
public class TokenBucketProperties {

    @Min(value = 1, message = "Capacity must be at least 1")
    private int capacity;

    @DecimalMin(
            value = "0.0",
            inclusive = false,
            message = "Refill rate must be positive"
    )
    private double refillRatePerSecond;

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public double getRefillRatePerSecond() {
        return refillRatePerSecond;
    }

    public void setRefillRatePerSecond(double refillRatePerSecond) {
        this.refillRatePerSecond = refillRatePerSecond;
    }
}