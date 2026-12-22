package com.urlshortener.service;

import com.urlshortener.service.RateLimiterService.RateLimitResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

    @Test
    @DisplayName("Should pass distinct unique member args to Redis Lua ZADD across calls")
    @SuppressWarnings("unchecked")
    void testRedisLuaExecutionPassesUniqueMemberArgument() {
        StringRedisTemplate mockRedis = mock(StringRedisTemplate.class);
        when(mockRedis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(1L, 9L))
                .thenReturn(List.of(1L, 8L));

        RateLimiterService redisBackedLimiter = new RateLimiterService(mockRedis);
        ReflectionTestUtils.setField(redisBackedLimiter, "rateLimitEnabled", true);
        ReflectionTestUtils.setField(redisBackedLimiter, "defaultRequestsPerMinute", 10);

        RateLimitResult first = redisBackedLimiter.checkRateLimit("10.0.0.1", "redirect", 10);
        RateLimitResult second = redisBackedLimiter.checkRateLimit("10.0.0.1", "redirect", 10);

        assertTrue(first.isAllowed());
        assertTrue(second.isAllowed());

        ArgumentCaptor<Object> memberCaptor = ArgumentCaptor.forClass(Object.class);
        verify(mockRedis, times(2)).execute(
                any(RedisScript.class),
                anyList(),
                any(),
                any(),
                any(),
                memberCaptor.capture()
        );

        List<Object> capturedMembers = memberCaptor.getAllValues();
        assertEquals(2, capturedMembers.size());
        assertNotEquals(capturedMembers.get(0), capturedMembers.get(1),
                "Each Lua ZADD invocation must supply a unique member to avoid same-ms collisions");
    }
}
