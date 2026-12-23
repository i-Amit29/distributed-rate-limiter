package com.ratelimiter.redis;

import com.ratelimiter.model.RateLimitDecision;

import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class RedisTokenBucketService {

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<List> tokenBucketScript;

    public RedisTokenBucketService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;

        this.tokenBucketScript = new DefaultRedisScript<>();
        this.tokenBucketScript.setLocation(
                new ClassPathResource("scripts/token_bucket.lua")
        );
        this.tokenBucketScript.setResultType(List.class);
    }

    public RateLimitDecision allowRequest(
            String bucketKey,
            double capacity,
            double refillRatePerSecond,
            long requestedTokens
    ) {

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

        List<?> result = redisTemplate.execute(
                tokenBucketScript,
                List.of(bucketKey),
                Double.toString(capacity),
                Double.toString(refillRatePerSecond),
                Long.toString(requestedTokens)
        );

        if (result == null || result.size() != 3) {
            throw new IllegalStateException(
                    "Redis Lua script returned an invalid result"
            );
        }

        long allowedValue = Long.parseLong(result.get(0).toString());
        long remainingTokens = Long.parseLong(result.get(1).toString());
        long retryAfterSeconds = Long.parseLong(result.get(2).toString());

        if (allowedValue != 0 && allowedValue != 1) {
            throw new IllegalStateException(
                    "Unexpected allowed value: " + allowedValue
            );
        }

        if (remainingTokens < 0 || retryAfterSeconds < 0) {
            throw new IllegalStateException(
                    "Redis returned negative rate limit values"
            );
        }

        return new RateLimitDecision(
                allowedValue == 1,
                remainingTokens,
                retryAfterSeconds
        );
    }
}