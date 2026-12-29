package com.ratelimiter.filter;

import com.ratelimiter.config.RedisFailureProperties;
import com.ratelimiter.config.RedisFailureStrategy;
import com.ratelimiter.config.SlidingWindowProperties;
import com.ratelimiter.metrics.RateLimiterMetrics;
import com.ratelimiter.model.SlidingWindowDecision;
import com.ratelimiter.redis.RedisSlidingWindowService;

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
public class SlidingWindowRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log =
            LoggerFactory.getLogger(SlidingWindowRateLimitFilter.class);

    private final RedisSlidingWindowService redisSlidingWindowService;
    private final SlidingWindowProperties slidingWindowProperties;
    private final RedisFailureProperties redisFailureProperties;
    private final ClientIpResolver clientIpResolver;
    private final RateLimiterMetrics rateLimiterMetrics;

    public SlidingWindowRateLimitFilter(
            RedisSlidingWindowService redisSlidingWindowService,
            SlidingWindowProperties slidingWindowProperties,
            RedisFailureProperties redisFailureProperties,
            ClientIpResolver clientIpResolver,
            RateLimiterMetrics rateLimiterMetrics) {

        this.redisSlidingWindowService = redisSlidingWindowService;
        this.slidingWindowProperties = slidingWindowProperties;
        this.redisFailureProperties = redisFailureProperties;
        this.clientIpResolver = clientIpResolver;
        this.rateLimiterMetrics = rateLimiterMetrics;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/sliding-window/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String clientIp = clientIpResolver.resolve(request);

        String key = "rate_limit:sliding-window:" + clientIp;

        SlidingWindowDecision decision;

        try {

            decision = redisSlidingWindowService.allowRequest(
                    key,
                    slidingWindowProperties.getMaxRequests(),
                    slidingWindowProperties.getWindowMs());

        } catch (DataAccessException exception) {

            log.error(
                    "Redis failure while processing Sliding Window request",
                    exception);

            rateLimiterMetrics.recordSlidingWindowRedisFailure();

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
                String.valueOf(slidingWindowProperties.getMaxRequests()));

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(decision.remainingRequests()));

        if (decision.allowed()) {

            rateLimiterMetrics.recordSlidingWindowAllowed();

            filterChain.doFilter(request, response);

        } else {

            rateLimiterMetrics.recordSlidingWindowRejected();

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