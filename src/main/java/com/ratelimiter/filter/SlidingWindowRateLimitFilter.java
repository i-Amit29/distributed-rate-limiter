package com.ratelimiter.filter;

import com.ratelimiter.config.SlidingWindowProperties;
import com.ratelimiter.metrics.RateLimiterMetrics;
import com.ratelimiter.model.SlidingWindowDecision;
import com.ratelimiter.redis.RedisSlidingWindowService;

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

    private final RedisSlidingWindowService redisSlidingWindowService;
    private final SlidingWindowProperties slidingWindowProperties;
    private final ClientIpResolver clientIpResolver;
    private final RateLimiterMetrics rateLimiterMetrics;

    public SlidingWindowRateLimitFilter(
            RedisSlidingWindowService redisSlidingWindowService,
            SlidingWindowProperties slidingWindowProperties,
            ClientIpResolver clientIpResolver,
            RateLimiterMetrics rateLimiterMetrics) {

        this.redisSlidingWindowService = redisSlidingWindowService;
        this.slidingWindowProperties = slidingWindowProperties;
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

        // Resolve the client IP using trusted proxy configuration.
        String clientIp = clientIpResolver.resolve(request);

        // Create a separate Redis key for Sliding Window.
        String key = "rate_limit:sliding-window:" + clientIp;

        // Ask Redis whether the request is allowed.
        SlidingWindowDecision decision =
                redisSlidingWindowService.allowRequest(
                        key,
                        slidingWindowProperties.getMaxRequests(),
                        slidingWindowProperties.getWindowMs());

        // Add rate-limit information to the response.
        response.setHeader(
                "X-RateLimit-Limit",
                String.valueOf(slidingWindowProperties.getMaxRequests()));

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(decision.remainingRequests()));

        if (decision.allowed()) {

            // Record an accepted Sliding Window request.
            rateLimiterMetrics.recordSlidingWindowAllowed();

            filterChain.doFilter(request, response);

        } else {

            // Record a rejected Sliding Window request.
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
}