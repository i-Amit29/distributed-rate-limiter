package com.ratelimiter.filter;
import org.springframework.http.HttpStatus;
import com.ratelimiter.redis.RedisTokenBucketService;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RedisTokenBucketService redisTokenBucketService;

    private static final int BUCKET_CAPACITY = 5;
    private static final double REFILL_RATE = 1.0;

    public RateLimitFilter(
            RedisTokenBucketService redisTokenBucketService) {

        this.redisTokenBucketService = redisTokenBucketService;
    }
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // 1. Identify the client
        String clientIp = request.getRemoteAddr();

        // 2. Create a unique Redis bucket key for this client
        String bucketKey = "rate_limit:" + clientIp;

        // 3. Ask Redis whether this request is allowed
        boolean allowed = redisTokenBucketService.allowRequest(
                bucketKey,
                BUCKET_CAPACITY,
                REFILL_RATE,
                1
        );

        // 4. Allow or reject the request
        if (allowed) {
            filterChain.doFilter(request, response);
        } else {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");

            response.getWriter().write(
                    "{\"error\":\"Too Many Requests\","
                            + "\"message\":\"Rate limit exceeded. Try again later.\"}"
            );
        }
    }
}