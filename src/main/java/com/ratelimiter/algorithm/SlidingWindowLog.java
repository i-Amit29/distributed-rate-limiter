package com.ratelimiter.algorithm;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;

public class SlidingWindowLog {
    private final int maxRequests;

    private final long windowNanos;

    private final Deque<Long> requestTimestamps;
    public SlidingWindowLog(int maxRequests, Duration window) {

        if (maxRequests <= 0) {
            throw new IllegalArgumentException(
                    "Maximum requests must be positive"
            );
        }

        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException(
                    "Window duration must be positive"
            );
        }

        this.maxRequests = maxRequests;
        this.windowNanos = window.toNanos();
        this.requestTimestamps = new ArrayDeque<>();
    }
    public synchronized boolean allowRequest() {

        // 1. Get the current monotonic time
        long now = System.nanoTime();

        // 2. Remove timestamps outside the sliding window
        while (!requestTimestamps.isEmpty()
                && now - requestTimestamps.peekFirst() >= windowNanos) {

            requestTimestamps.removeFirst();
        }

        // 3. Check whether the request limit has been reached
        if (requestTimestamps.size() >= maxRequests) {
            return false;
        }

        // 4. Record this new request
        requestTimestamps.addLast(now);

        return true;
    }
}
