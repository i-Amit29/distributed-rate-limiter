package com.ratelimiter.filter;

import com.ratelimiter.config.RedisFailureProperties;
import com.ratelimiter.config.RedisFailureStrategy;
import com.ratelimiter.config.TokenBucketProperties;
import com.ratelimiter.metrics.RateLimiterMetrics;
import com.ratelimiter.model.RateLimitDecision;
import com.ratelimiter.redis.RedisTokenBucketService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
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

    private static final Logger log =
            LoggerFactory.getLogger(RateLimitFilter.class);

    private final RedisTokenBucketService redisTokenBucketService;
    private final TokenBucketProperties tokenBucketProperties;
    private final RedisFailureProperties redisFailureProperties;
    private final ClientIpResolver clientIpResolver;
    private final RateLimiterMetrics rateLimiterMetrics;

    public RateLimitFilter(
            RedisTokenBucketService redisTokenBucketService,
            TokenBucketProperties tokenBucketProperties,
            RedisFailureProperties redisFailureProperties,
            ClientIpResolver clientIpResolver,
            RateLimiterMetrics rateLimiterMetrics) {

        this.redisTokenBucketService = redisTokenBucketService;
        this.tokenBucketProperties = tokenBucketProperties;
        this.redisFailureProperties = redisFailureProperties;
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

        String clientIp = clientIpResolver.resolve(request);

        String bucketKey = "rate_limit:" + clientIp;

        RateLimitDecision decision;

        try {

            decision = redisTokenBucketService.allowRequest(
                    bucketKey,
                    tokenBucketProperties.getCapacity(),
                    tokenBucketProperties.getRefillRatePerSecond(),
                    1);

        } catch (DataAccessException exception) {

            log.error(
                    "Redis failure while processing Token Bucket request",
                    exception);

            rateLimiterMetrics.recordTokenBucketRedisFailure();

            if (redisFailureProperties.getFailureStrategy()
                    == RedisFailureStrategy.FAIL_OPEN) {

                // Redis is unavailable, but the request may continue.
                filterChain.doFilter(request, response);
                return;
            }

            // FAIL_CLOSED: reject because rate limiting is unavailable.
            writeServiceUnavailable(response);
            return;
        }

        response.setHeader(
                "X-RateLimit-Limit",
                String.valueOf(tokenBucketProperties.getCapacity()));

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(decision.remainingTokens()));

        if (decision.allowed()) {

            rateLimiterMetrics.recordTokenBucketAllowed();

            filterChain.doFilter(request, response);

        } else {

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

    private void writeServiceUnavailable(
            HttpServletResponse response) throws IOException {

        response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        response.setContentType("application/json");

        response.getWriter().write(
                "{\"error\":\"Service Unavailable\","
                        + "\"message\":\"Rate limiting is temporarily unavailable.\"}");
    }
}