package com.ratelimiter.algorithm;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SlidingWindowLogTest {

    @Test
    void shouldAllowRequestsUpToTheLimit() {

        SlidingWindowLog limiter =
                new SlidingWindowLog(5, Duration.ofSeconds(60));

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.allowRequest());
        }
    }

    @Test
    void shouldRejectRequestsWhenLimitIsReached() {

        SlidingWindowLog limiter =
                new SlidingWindowLog(3, Duration.ofSeconds(60));

        assertTrue(limiter.allowRequest());
        assertTrue(limiter.allowRequest());
        assertTrue(limiter.allowRequest());

        assertFalse(limiter.allowRequest());
    }

    @Test
    void shouldAllowRequestsAgainAfterWindowExpires()
            throws InterruptedException {

        SlidingWindowLog limiter =
                new SlidingWindowLog(1, Duration.ofMillis(200));

        assertTrue(limiter.allowRequest());

        assertFalse(limiter.allowRequest());

        Thread.sleep(250);

        assertTrue(limiter.allowRequest());
    }
    @Test
    void shouldAllowOnlyLimitRequestsWhenManyArriveConcurrently()
            throws Exception {

        SlidingWindowLog limiter =
                new SlidingWindowLog(5, Duration.ofSeconds(60));

        int numberOfRequests = 20;

        ExecutorService executor =
                Executors.newFixedThreadPool(numberOfRequests);

        CountDownLatch ready = new CountDownLatch(numberOfRequests);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<Boolean>> results = new ArrayList<>();

        try {
            for (int i = 0; i < numberOfRequests; i++) {

                Future<Boolean> result = executor.submit(() -> {
                    ready.countDown();

                    start.await();

                    return limiter.allowRequest();
                });

                results.add(result);
            }

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS),
                    "All worker threads should be ready"
            );

            // Release all requests together.
            start.countDown();

            int allowedRequests = 0;

            for (Future<Boolean> result : results) {
                if (result.get()) {
                    allowedRequests++;
                }
            }

            assertEquals(
                    5,
                    allowedRequests,
                    "Only 5 requests should be allowed"
            );

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }
    @Test
    void shouldRejectZeroMaxRequests() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new SlidingWindowLog(0, Duration.ofSeconds(60))
        );
    }

    @Test
    void shouldRejectInvalidWindowDuration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new SlidingWindowLog(5, Duration.ZERO)
        );
    }
}