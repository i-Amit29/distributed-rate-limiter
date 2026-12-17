package com.ratelimiter.algorithm;

public class TokenBucket {
    private final double capacity;
    private final double refillRatePerSecond;

    private double availableTokens;
    private long lastRefillNanos;

    public TokenBucket(double capacity, double refillRatePerSecond) {
        if (!Double.isFinite(capacity) || capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive");
        }
        if (!Double.isFinite(refillRatePerSecond) || refillRatePerSecond <= 0) {
            throw new IllegalArgumentException("Refill rate must be positive");
        }
        this.capacity = capacity;
        this.refillRatePerSecond = refillRatePerSecond;

        this.availableTokens = capacity;
        this.lastRefillNanos = System.nanoTime();
    }
    private void refill() {
        long now = System.nanoTime();
        long elapsedNanos = now - lastRefillNanos;
        double elapsedSeconds = elapsedNanos / 1_000_000_000.0;
        double tokensToAdd = elapsedSeconds * refillRatePerSecond;

        availableTokens = Math.min(capacity, availableTokens + tokensToAdd);
        lastRefillNanos = now;
    }
    public synchronized boolean tryConsume() {
        refill();
        if (availableTokens >= 1.0) {
            availableTokens--;
            return true;
        }
        return false;
    }
}