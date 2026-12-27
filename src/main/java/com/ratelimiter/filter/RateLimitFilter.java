package com.ratelimiter.filter;

import com.ratelimiter.config.TokenBucketProperties;
import com.ratelimiter.metrics.RateLimiterMetrics;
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
    private final ClientIpResolver clientIpResolver;
    private final RateLimiterMetrics rateLimiterMetrics;

    public RateLimitFilter(
            RedisTokenBucketService redisTokenBucketService,
            TokenBucketProperties tokenBucketProperties,
            ClientIpResolver clientIpResolver,
            RateLimiterMetrics rateLimiterMetrics) {

        this.redisTokenBucketService = redisTokenBucketService;
        this.tokenBucketProperties = tokenBucketProperties;
        this.clientIpResolver = clientIpResolver;
        this.rateLimiterMetrics = rateLimiterMetrics;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {

        String requestUri = request.getRequestURI();

        return requestUri.startsWith("/api/sliding-window/")
                || requestUri.startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        // Resolve the actual client IP using the trusted proxy configuration.
        String clientIp = clientIpResolver.resolve(request);

        // Create a unique Redis bucket key for this client.
        String bucketKey = "rate_limit:" + clientIp;

        // Ask Redis whether this request is allowed.
        RateLimitDecision decision = redisTokenBucketService.allowRequest(
                bucketKey,
                tokenBucketProperties.getCapacity(),
                tokenBucketProperties.getRefillRatePerSecond(),
                1);

        // Add rate-limit information to the HTTP response.
        response.setHeader(
                "X-RateLimit-Limit",
                String.valueOf(tokenBucketProperties.getCapacity()));

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(decision.remainingTokens()));

        if (decision.allowed()) {

            // Record an accepted Token Bucket request.
            rateLimiterMetrics.recordTokenBucketAllowed();

            // Continue processing the request.
            filterChain.doFilter(request, response);

        } else {

            // Record a rejected Token Bucket request.
            rateLimiterMetrics.recordTokenBucketRejected();

            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");

            response.setHeader(
                    "Retry-After",
                    String.valueOf(decision.retryAfterSeconds()));

            response.getWriter().write(
                    "{\"error\":\"Too Many Requests\","
                            + "\"message\":\"Rate limit exceeded. Try again later.\"}");
        }
    }
}