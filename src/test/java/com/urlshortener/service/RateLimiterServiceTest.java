package com.urlshortener.service;

import com.urlshortener.service.RateLimiterService.RateLimitResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("RateLimiterService Local Fallback & Limiting Tests")
class RateLimiterServiceTest {

    private RateLimiterService rateLimiterService;

    @BeforeEach
    void setUp() {
        // Test with null redisTemplate to verify robust local in-memory fallback
        rateLimiterService = new RateLimiterService(null);
        ReflectionTestUtils.setField(rateLimiterService, "rateLimitEnabled", true);
        ReflectionTestUtils.setField(rateLimiterService, "defaultRequestsPerMinute", 5);
    }

    @Test
    @DisplayName("Should allow requests within specified limit")
    void testRateLimit_WithinThreshold() {
        String testIp = "192.168.1.100";
        RateLimitResult result = rateLimiterService.checkRateLimit(testIp, "test", 5);

        assertTrue(result.isAllowed());
        assertEquals(5, result.getLimit());
        assertEquals(4, result.getRemaining());
    }

    @Test
    @DisplayName("Should block requests when limit is exceeded")
    void testRateLimit_Exceeded() {
        String testIp = "192.168.1.101";

        // Consume all 3 allowed requests
        for (int i = 0; i < 3; i++) {
            RateLimitResult r = rateLimiterService.checkRateLimit(testIp, "test-action", 3);
            assertTrue(r.isAllowed(), "Request " + (i + 1) + " should be permitted");
        }

        // 4th request should be blocked
        RateLimitResult blocked = rateLimiterService.checkRateLimit(testIp, "test-action", 3);
        assertFalse(blocked.isAllowed(), "Request beyond threshold must be blocked");
        assertEquals(0, blocked.getRemaining());
    }
}
