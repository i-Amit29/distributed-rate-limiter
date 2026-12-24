package com.ratelimiter.filter;

import com.ratelimiter.config.TokenBucketProperties;
import com.ratelimiter.model.RateLimitDecision;
import com.ratelimiter.redis.RedisTokenBucketService;

import org.springframework.http.HttpStatus;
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
    private final TokenBucketProperties tokenBucketProperties;

    public RateLimitFilter(
            RedisTokenBucketService redisTokenBucketService,
            TokenBucketProperties tokenBucketProperties) {

        this.redisTokenBucketService = redisTokenBucketService;
        this.tokenBucketProperties = tokenBucketProperties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/sliding-window/");
    }
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String clientIp = request.getRemoteAddr();
        String bucketKey = "rate_limit:" + clientIp;

        RateLimitDecision decision =
                redisTokenBucketService.allowRequest(
                        bucketKey,
                        tokenBucketProperties.getCapacity(),
                        tokenBucketProperties.getRefillRatePerSecond(),
                        1
                );

        // Tell the client its rate limit.
        response.setHeader(
                "X-RateLimit-Limit",
                String.valueOf(tokenBucketProperties.getCapacity())
        );

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(decision.remainingTokens())
        );

        if (decision.allowed()) {
            filterChain.doFilter(request, response);

        } else {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");

            response.setHeader(
                    "Retry-After",
                    String.valueOf(decision.retryAfterSeconds())
            );

            response.getWriter().write(
                    "{\"error\":\"Too Many Requests\","
                            + "\"message\":\"Rate limit exceeded. Try again later.\"}"
            );
        }
    }
}