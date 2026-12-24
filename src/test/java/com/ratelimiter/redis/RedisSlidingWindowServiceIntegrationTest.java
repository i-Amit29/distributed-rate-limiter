package com.ratelimiter.redis;

import com.ratelimiter.model.SlidingWindowDecision;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RedisSlidingWindowServiceIntegrationTest {

    @Autowired
    private RedisSlidingWindowService slidingWindowService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void shouldAllowRequestsUntilWindowIsFull() {

        String bucketKey = "test:sliding:" + UUID.randomUUID();

        try {
            SlidingWindowDecision first =
                    slidingWindowService.allowRequest(bucketKey, 2, 60_000);

            assertTrue(first.allowed());
            assertEquals(1, first.remainingRequests());
            assertEquals(0, first.retryAfterSeconds());

            SlidingWindowDecision second =
                    slidingWindowService.allowRequest(bucketKey, 2, 60_000);

            assertTrue(second.allowed());
            assertEquals(0, second.remainingRequests());

            SlidingWindowDecision third =
                    slidingWindowService.allowRequest(bucketKey, 2, 60_000);

            assertFalse(third.allowed());
            assertEquals(0, third.remainingRequests());
            assertTrue(third.retryAfterSeconds() > 0);

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }

    @Test
    void shouldAllowRequestsAfterOldTimestampsExpire()
            throws InterruptedException {

        String bucketKey = "test:expiry:" + UUID.randomUUID();

        try {
            SlidingWindowDecision first =
                    slidingWindowService.allowRequest(bucketKey, 2, 2_000);

            assertTrue(first.allowed());
            assertEquals(1, first.remainingRequests());

            Thread.sleep(1_200);

            SlidingWindowDecision second =
                    slidingWindowService.allowRequest(bucketKey, 2, 2_000);

            assertTrue(second.allowed());
            assertEquals(0, second.remainingRequests());

            // The first request is now outside the sliding window.
            Thread.sleep(900);

            SlidingWindowDecision third =
                    slidingWindowService.allowRequest(bucketKey, 2, 2_000);

            assertTrue(third.allowed());
            assertEquals(0, third.remainingRequests());

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }

    @Test
    void shouldAllowOnlyCapacityRequestsWhenManyArriveConcurrently()
            throws Exception {

        String bucketKey = "test:concurrent:" + UUID.randomUUID();

        int numberOfRequests = 20;
        int bucketCapacity = 5;

        ExecutorService executor =
                Executors.newFixedThreadPool(numberOfRequests);

        CountDownLatch ready = new CountDownLatch(numberOfRequests);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<SlidingWindowDecision>> results = new ArrayList<>();

        try {
            for (int i = 0; i < numberOfRequests; i++) {

                Future<SlidingWindowDecision> result = executor.submit(() -> {
                    ready.countDown();
                    start.await();

                    return slidingWindowService.allowRequest(
                            bucketKey, bucketCapacity, 60_000
                    );
                });

                results.add(result);
            }

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS),
                    "All worker threads should be ready"
            );

            start.countDown();

            int allowedRequests = 0;

            for (Future<SlidingWindowDecision> result : results) {
                if (result.get().allowed()) {
                    allowedRequests++;
                }
            }

            assertEquals(
                    bucketCapacity,
                    allowedRequests,
                    "Only 5 requests should be allowed"
            );

        } finally {
            start.countDown();
            executor.shutdownNow();
            redisTemplate.delete(bucketKey);
        }
    }

    @Test
    void shouldRejectInvalidConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> slidingWindowService.allowRequest(
                        "test:invalid", 0, 1_000
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> slidingWindowService.allowRequest(
                        "test:invalid", 5, 0
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> slidingWindowService.allowRequest(
                        " ", 5, 1_000
                )
        );
    }

    @Test
    void shouldSetExpirationOnRedisBucket() {

        String bucketKey = "test:ttl:" + UUID.randomUUID();

        try {
            SlidingWindowDecision decision =
                    slidingWindowService.allowRequest(
                            bucketKey, 10, 10_000
                    );

            assertTrue(decision.allowed());

            Long ttl = redisTemplate.getExpire(
                    bucketKey,
                    TimeUnit.MILLISECONDS
            );

            assertNotNull(ttl);
            assertTrue(ttl > 0);
            assertTrue(ttl <= 10_000);

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }
}