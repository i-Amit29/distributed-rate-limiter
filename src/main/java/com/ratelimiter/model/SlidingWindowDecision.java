package com.ratelimiter.model;

public record SlidingWindowDecision(
        boolean allowed,
        long remainingRequests,
        long retryAfterSeconds
) {
}