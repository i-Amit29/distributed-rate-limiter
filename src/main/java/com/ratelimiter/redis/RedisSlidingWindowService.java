package com.ratelimiter.redis;

import com.ratelimiter.model.SlidingWindowDecision;

import java.util.List;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class RedisSlidingWindowService {

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<List> slidingWindowScript;

    public RedisSlidingWindowService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;

        this.slidingWindowScript = new DefaultRedisScript<>();
        this.slidingWindowScript.setLocation(
                new ClassPathResource("scripts/sliding_window_log.lua")
        );
        this.slidingWindowScript.setResultType(List.class);
    }

    public SlidingWindowDecision allowRequest(
            String bucketKey,
            int maxRequests,
            long windowMs
    ) {

        if (bucketKey == null || bucketKey.isBlank()) {
            throw new IllegalArgumentException("Bucket key cannot be empty");
        }

        if (maxRequests <= 0) {
            throw new IllegalArgumentException(
                    "Maximum requests must be positive"
            );
        }

        if (windowMs <= 0) {
            throw new IllegalArgumentException(
                    "Window duration must be positive"
            );
        }

        // Every request needs a unique identifier.
        String requestId = UUID.randomUUID().toString();

        // Execute the Lua script atomically in Redis.
        List<?> result = redisTemplate.execute(
                slidingWindowScript,
                List.of(bucketKey),
                Integer.toString(maxRequests),
                Long.toString(windowMs),
                requestId
        );

        if (result == null || result.size() != 3) {
            throw new IllegalStateException(
                    "Redis Lua script returned an invalid result"
            );
        }

        long allowedValue = Long.parseLong(result.get(0).toString());
        long remainingRequests = Long.parseLong(result.get(1).toString());
        long retryAfterSeconds = Long.parseLong(result.get(2).toString());

        if (allowedValue != 0 && allowedValue != 1) {
            throw new IllegalStateException(
                    "Unexpected allowed value: " + allowedValue
            );
        }

        if (remainingRequests < 0 || remainingRequests > maxRequests
                || retryAfterSeconds < 0) {
            throw new IllegalStateException(
                    "Redis returned invalid sliding window values"
            );
        }

        return new SlidingWindowDecision(
                allowedValue == 1,
                remainingRequests,
                retryAfterSeconds
        );
    }
}