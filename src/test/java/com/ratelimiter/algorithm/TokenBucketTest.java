package com.ratelimiter.algorithm;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;


class TokenBucketTest {
    @Test
    void shouldAllowRequestsUpToBucketCapacity() {
        TokenBucket bucket = new TokenBucket(5, 1);

        assertTrue(bucket.tryConsume());
        assertTrue(bucket.tryConsume());
        assertTrue(bucket.tryConsume());
        assertTrue(bucket.tryConsume());
        assertTrue(bucket.tryConsume());

        assertFalse(bucket.tryConsume());
    }
    @Test
    void shouldRefillTokensAfterWaiting() throws InterruptedException {
        TokenBucket bucket = new TokenBucket(5, 1);
        // Consume all 5 tokens
        for (int i = 0; i < 5; i++) {
            assertTrue(bucket.tryConsume());
        }
        // Bucket should now be empty
        assertFalse(bucket.tryConsume());

        // Wait for approximately 1 second
        Thread.sleep(1100);

        // A new token should now be available
        assertTrue(bucket.tryConsume());
    }
    @Test
    void shouldRejectZeroCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new TokenBucket(0, 1));
    }
    @Test
    void shouldRejectNegativeRefillRate() {
        assertThrows(IllegalArgumentException.class, () -> new TokenBucket(5, -1));
    }
    @Test
    void shouldAllowOnlyCapacityRequestsUnderConcurrentAccess() throws Exception {
        int capacity = 5;
        int requestCount = 20;
        TokenBucket bucket = new TokenBucket(capacity, 0.000001);
        ExecutorService executor = Executors.newFixedThreadPool(requestCount);
        CountDownLatch startSignal = new CountDownLatch(1);

        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < requestCount; i++) {
                Future<Boolean> result = executor.submit(() -> {startSignal.await();return bucket.tryConsume();});
                results.add(result);
            }
            startSignal.countDown();
            int allowedRequests = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    allowedRequests++;
                }
            }
            assertEquals(capacity, allowedRequests);
        } finally {
            executor.shutdownNow();
        }
    }
    @Test
    void shouldRejectNegativeCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new TokenBucket(-1, 1));
    }
    @Test
    void shouldRejectZeroRefillRate() {
        assertThrows(IllegalArgumentException.class, () -> new TokenBucket(5, 0));
    }
    @Test
    void shouldRejectNaNCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new TokenBucket(Double.NaN, 1));
    }
    @Test
    void shouldRejectInfiniteCapacity() {
        assertThrows(IllegalArgumentException.class,() -> new TokenBucket(Double.POSITIVE_INFINITY, 1));
    }
    @Test
    void shouldRejectNaNRefillRate() {
        assertThrows(IllegalArgumentException.class, () -> new TokenBucket(5, Double.NaN));
    }
    @Test
    void shouldRejectInfiniteRefillRate() {
        assertThrows(IllegalArgumentException.class, () -> new TokenBucket(5, Double.POSITIVE_INFINITY));
    }
}