package com.ratelimiter.filter;

import com.ratelimiter.config.SlidingWindowProperties;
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

    private final RedisSlidingWindowService slidingWindowService;
    private final SlidingWindowProperties slidingWindowProperties;
    private final ClientIpResolver clientIpResolver;

    public SlidingWindowRateLimitFilter(
            RedisSlidingWindowService slidingWindowService,
            SlidingWindowProperties slidingWindowProperties,
            ClientIpResolver clientIpResolver) {

        this.slidingWindowService = slidingWindowService;
        this.slidingWindowProperties = slidingWindowProperties;
        this.clientIpResolver = clientIpResolver;
    }

    // Run this filter only for Sliding Window API requests.
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI()
                .startsWith("/api/sliding-window/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // 1. Resolve the actual client IP.
        String clientIp = clientIpResolver.resolve(request);

        // 2. Create a separate Redis key for Sliding Window.
        String bucketKey = "rate_limit:sliding-window:" + clientIp;

        // 3. Check the request using Redis.
        SlidingWindowDecision decision =
                slidingWindowService.allowRequest(
                        bucketKey,
                        slidingWindowProperties.getMaxRequests(),
                        slidingWindowProperties.getWindowMs()
                );

        // 4. Return rate-limit information.
        response.setHeader(
                "X-RateLimit-Limit",
                String.valueOf(
                        slidingWindowProperties.getMaxRequests()
                )
        );

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(decision.remainingRequests())
        );

        // 5. Allow or reject the request.
        if (decision.allowed()) {

            filterChain.doFilter(request, response);

        } else {

            response.setStatus(
                    HttpStatus.TOO_MANY_REQUESTS.value()
            );

            response.setContentType("application/json");

            response.setHeader(
                    "Retry-After",
                    String.valueOf(decision.retryAfterSeconds())
            );

            response.getWriter().write(
                    "{\"error\":\"Too Many Requests\","
                            + "\"message\":\"Sliding window rate limit exceeded. Try again later.\"}"
            );
        }
    }
}