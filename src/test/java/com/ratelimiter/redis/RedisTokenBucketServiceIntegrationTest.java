package com.ratelimiter.redis;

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
            // First request: should be allowed
            assertTrue(redisTokenBucketService.allowRequest(
                    bucketKey, 2, 0.000001, 1
            ));

            // Second request: should also be allowed
            assertTrue(redisTokenBucketService.allowRequest(
                    bucketKey, 2, 0.000001, 1
            ));

            // Third request: bucket is empty, so reject
            assertFalse(redisTokenBucketService.allowRequest(
                    bucketKey, 2, 0.000001, 1
            ));

        } finally {
            // Clean up test data from Redis
            redisTemplate.delete(bucketKey);
        }
    }

    @Test
    void shouldRefillTokensOverTime() throws InterruptedException {

        String bucketKey = "test:refill:" + UUID.randomUUID();

        try {
            // Consume both available tokens.
            assertTrue(redisTokenBucketService.allowRequest(
                    bucketKey, 2, 1, 2
            ));

            // Wait long enough to regenerate at least one token.
            Thread.sleep(1200);

            // The bucket should now have at least one token.
            assertTrue(redisTokenBucketService.allowRequest(
                    bucketKey, 2, 1, 1
            ));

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

        List<Future<Boolean>> results = new ArrayList<>();

        try {
            for (int i = 0; i < numberOfRequests; i++) {

                Future<Boolean> result = executor.submit(() -> {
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

            for (Future<Boolean> result : results) {
                if (result.get()) {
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
            // Execute the Token Bucket script through Java.
            assertTrue(redisTokenBucketService.allowRequest(
                    bucketKey, 60, 1, 1
            ));

            // Read the remaining TTL from Redis.
            Long ttl = redisTemplate.getExpire(
                    bucketKey,
                    TimeUnit.MILLISECONDS
            );

            // The bucket should have a positive TTL.
            assertNotNull(ttl);
            assertTrue(ttl > 0, "Bucket should have an expiration");

            // The TTL should not exceed our configured 60 seconds.
            assertTrue(
                    ttl <= 60_000,
                    "Bucket TTL should not exceed 60 seconds"
            );

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }
}