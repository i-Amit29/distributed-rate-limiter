package com.ratelimiter.redis;

import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class RedisTokenBucketService {

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> tokenBucketScript;

    public RedisTokenBucketService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;

        this.tokenBucketScript = new DefaultRedisScript<>();
        this.tokenBucketScript.setLocation(
                new ClassPathResource("scripts/token_bucket.lua")
        );
        this.tokenBucketScript.setResultType(Long.class);
    }
    public boolean allowRequest(String bucketKey,
            double capacity, double refillRatePerSecond, long requestedTokens) {
        if (bucketKey == null || bucketKey.isBlank()) {
            throw new IllegalArgumentException("Bucket key cannot be empty");
        }

        if (!Double.isFinite(capacity) || capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive");
        }

        if (!Double.isFinite(refillRatePerSecond)
                || refillRatePerSecond <= 0) {
            throw new IllegalArgumentException("Refill rate must be positive");
        }

        if (requestedTokens <= 0) {
            throw new IllegalArgumentException(
                    "Requested tokens must be positive"
            );
        }

        Long result = redisTemplate.execute(tokenBucketScript, List.of(bucketKey), Double.toString(capacity),
                Double.toString(refillRatePerSecond), Long.toString(requestedTokens));
        if (result == null) {
            throw new IllegalStateException(
                    "Redis Lua script returned no result"
            );
        }

        if (result != 0L && result != 1L) {
            throw new IllegalStateException(
                    "Unexpected result from Redis Lua script: " + result
            );
        }

        return result == 1L;
    }
}