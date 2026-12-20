package com.ratelimiter.filter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
class RateLimitFilterIntegrationTest {

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private StringRedisTemplate redisTemplate;
    @Test
    void shouldAllowFiveRequestsAndRejectSixth() throws Exception {

        String clientIp = "test-" + UUID.randomUUID();
        String bucketKey = "rate_limit:" + clientIp;

        try {
            // First five requests should be allowed.
            for (int i = 0; i < 5; i++) {

                MockHttpServletResponse response = sendRequest(clientIp);

                assertEquals(200, response.getStatus());
            }

            // Sixth request should be rejected.
            MockHttpServletResponse response = sendRequest(clientIp);

            assertEquals(429, response.getStatus());

            assertTrue(
                    response.getContentAsString()
                            .contains("Too Many Requests")
            );

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }
    private MockHttpServletResponse sendRequest(String clientIp)
            throws Exception {

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(clientIp);

        MockHttpServletResponse response = new MockHttpServletResponse();

        MockFilterChain filterChain = new MockFilterChain();

        rateLimitFilter.doFilter(request, response, filterChain);

        return response;
    }
    
}