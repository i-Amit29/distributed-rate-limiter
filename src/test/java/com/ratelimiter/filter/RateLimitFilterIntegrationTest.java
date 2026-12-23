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
@SpringBootTest(properties =
        "rate-limiter.token-bucket.refill-rate-per-second=0.000001")
class RateLimitFilterIntegrationTest {

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private StringRedisTemplate redisTemplate;
    
    private MockHttpServletResponse sendRequest(String clientIp)
            throws Exception {

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(clientIp);

        MockHttpServletResponse response = new MockHttpServletResponse();

        MockFilterChain filterChain = new MockFilterChain();

        rateLimitFilter.doFilter(request, response, filterChain);

        return response;
    }
    @Test
    void shouldReturnRateLimitHeadersAndRejectEleventh()
            throws Exception {

        String clientIp = "test-" + UUID.randomUUID();
        String bucketKey = "rate_limit:" + clientIp;

        try {
            // First request should be accepted.
            MockHttpServletResponse firstResponse = sendRequest(clientIp);

            assertEquals(200, firstResponse.getStatus());
            assertEquals("10",
                    firstResponse.getHeader("X-RateLimit-Limit"));
            assertEquals("9",
                    firstResponse.getHeader("X-RateLimit-Remaining"));

            // Send the remaining 9 requests.
            for (int i = 1; i < 10; i++) {
                MockHttpServletResponse response = sendRequest(clientIp);
                assertEquals(200, response.getStatus());
            }

            // The 11th request should be rejected.
            MockHttpServletResponse rejectedResponse = sendRequest(clientIp);

            assertEquals(429, rejectedResponse.getStatus());

            assertEquals("10",
                    rejectedResponse.getHeader("X-RateLimit-Limit"));
            assertEquals("0",
                    rejectedResponse.getHeader("X-RateLimit-Remaining"));

            String retryAfter =
                    rejectedResponse.getHeader("Retry-After");

            assertNotNull(retryAfter);
            assertTrue(Long.parseLong(retryAfter) > 0);

            assertTrue(
                    rejectedResponse.getContentAsString()
                            .contains("Too Many Requests")
            );

        } finally {
            redisTemplate.delete(bucketKey);
        }
    }

}