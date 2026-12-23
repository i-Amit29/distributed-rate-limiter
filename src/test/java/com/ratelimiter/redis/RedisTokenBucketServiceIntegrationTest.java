package com.ratelimiter.redis;

import com.ratelimiter.model.RateLimitDecision;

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
class RedisTokenBucketServiceIntegrationTest {

    @Autowired
    private RedisTokenBucketService redisTokenBucketService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void shouldAllowRequestsUntilBucketIsEmpty() {

        String bucketKey = "test:rate-limiter:" + UUID.randomUUID();

        try {
            // First request: allowed, one token remains.
            RateLimitDecision first = redisTokenBucketService.allowRequest(
                    bucketKey, 2, 0.000001, 1
            );

            assertTrue(first.allowed());
            assertEquals(1, first.remainingTokens());
            assertEquals(0, first.retryAfterSeconds());

            // Second request: allowed, bucket becomes empty.
            RateLimitDecision second = redisTokenBucketService.allowRequest(
                    bucketKey, 2, 0.000001, 1
            );

            assertTrue(second.allowed());
            assertEquals(0, second.remainingTokens());
            assertEquals(0, second.retryAfterSeconds());

            // Third request: rejected, tokens are exhausted.
            RateLimitDecision third = redisTokenBucketService.allowRequest(
                    bucketKey, 2, 0.000001, 1
            );

            assertFalse(third.allowed());
            assertEquals(0, third.remainingTokens());
            assertTrue(third.retryAfterSeconds() > 0);

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }

    @Test
    void shouldRefillTokensOverTime() throws InterruptedException {

        String bucketKey = "test:refill:" + UUID.randomUUID();

        try {
            // Consume both available tokens.
            RateLimitDecision initial = redisTokenBucketService.allowRequest(
                    bucketKey, 2, 1, 2
            );

            assertTrue(initial.allowed());
            assertEquals(0, initial.remainingTokens());

            // Wait long enough to regenerate at least one token.
            Thread.sleep(1200);

            // The bucket should now have at least one token.
            RateLimitDecision refilled = redisTokenBucketService.allowRequest(
                    bucketKey, 2, 1, 1
            );

            assertTrue(refilled.allowed());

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

        List<Future<RateLimitDecision>> results = new ArrayList<>();

        try {
            for (int i = 0; i < numberOfRequests; i++) {

                Future<RateLimitDecision> result = executor.submit(() -> {
                    ready.countDown();

                    start.await();

                    return redisTokenBucketService.allowRequest(
                            bucketKey, bucketCapacity, 0.000001, 1
                    );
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

            for (Future<RateLimitDecision> result : results) {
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
    void shouldSetExpirationOnRedisBucket() {

        String bucketKey = "test:ttl:" + UUID.randomUUID();

        try {
            RateLimitDecision decision =
                    redisTokenBucketService.allowRequest(
                            bucketKey, 60, 1, 1
                    );

            assertTrue(decision.allowed());

            // Read the remaining TTL from Redis.
            Long ttl = redisTemplate.getExpire(
                    bucketKey,
                    TimeUnit.MILLISECONDS
            );

            assertNotNull(ttl);
            assertTrue(ttl > 0, "Bucket should have an expiration");

            assertTrue(
                    ttl <= 60_000,
                    "Bucket TTL should not exceed 60 seconds"
            );

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }
}