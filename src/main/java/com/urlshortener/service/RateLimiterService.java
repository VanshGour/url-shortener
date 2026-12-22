package com.urlshortener.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Enterprise-grade distributed rate limiter using Redis Lua scripting for atomic execution.
 * Includes in-memory fallback if Redis is temporarily unreachable.
 */
@Service
public class RateLimiterService {

    private static final Logger log = LoggerFactory.getLogger(RateLimiterService.class);

    private final StringRedisTemplate redisTemplate;

    @Value("${app.ratelimit.enabled:true}")
    private boolean rateLimitEnabled;

    @Value("${app.ratelimit.requests-per-minute:60}")
    private int defaultRequestsPerMinute;

    // Redis sliding window Lua script (uses unique member ARGV[4] to prevent same-ms overwrites)
    private static final String LUA_SLIDING_WINDOW =
            "local key = KEYS[1]\n" +
            "local now = tonumber(ARGV[1])\n" +
            "local window = tonumber(ARGV[2])\n" +
            "local limit = tonumber(ARGV[3])\n" +
            "local member = ARGV[4]\n" +
            "local clearBefore = now - window\n" +
            "redis.call('ZREMRANGEBYSCORE', key, 0, clearBefore)\n" +
            "local currentRequests = redis.call('ZCARD', key)\n" +
            "if currentRequests < limit then\n" +
            "    redis.call('ZADD', key, now, member)\n" +
            "    redis.call('EXPIRE', key, math.ceil(window / 1000))\n" +
            "    return {1, limit - currentRequests - 1}\n" +
            "else\n" +
            "    return {0, 0}\n" +
            "end";

    private final DefaultRedisScript<java.util.List> slidingWindowScript;

    // In-memory fallback map (IP:Minute -> Request Count)
    private final ConcurrentHashMap<String, AtomicInteger> localFallbackCounts = new ConcurrentHashMap<>();

    @Autowired
    public RateLimiterService(@Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.slidingWindowScript = new DefaultRedisScript<>(LUA_SLIDING_WINDOW, java.util.List.class);
    }

    /**
     * Immutable result container holding rate-limit decision and RFC header values.
     */
    public static class RateLimitResult {
        private final boolean allowed;
        private final long limit;
        private final long remaining;
        private final long resetSeconds;

        public RateLimitResult(boolean allowed, long limit, long remaining, long resetSeconds) {
            this.allowed = allowed;
            this.limit = limit;
            this.remaining = remaining;
            this.resetSeconds = resetSeconds;
        }

        public boolean isAllowed() {
            return allowed;
        }

        public long getLimit() {
            return limit;
        }

        public long getRemaining() {
            return remaining;
        }

        public long getResetSeconds() {
            return resetSeconds;
        }
    }

    /**
     * Checks if the given client IP has exceeded the allowed request threshold.
     *
     * @param clientIp Client IP address
     * @param action   Category / action identifier (e.g., "create", "redirect")
     * @param limit    Maximum allowed requests within the 60-second window
     * @return RateLimitResult with status and metadata
     */
    public RateLimitResult checkRateLimit(String clientIp, String action, int limit) {
        if (!rateLimitEnabled) {
            return new RateLimitResult(true, limit, limit, 60);
        }

        String key = "ratelimit:" + action + ":" + clientIp;
        long nowMillis = System.currentTimeMillis();
        long windowMillis = 60_000L; // 60 seconds sliding window

        if (redisTemplate != null) {
            try {
                String uniqueMember = nowMillis + ":" + UUID.randomUUID();
                @SuppressWarnings("unchecked")
                java.util.List<Long> result = redisTemplate.execute(
                        slidingWindowScript,
                        Collections.singletonList(key),
                        String.valueOf(nowMillis),
                        String.valueOf(windowMillis),
                        String.valueOf(limit),
                        uniqueMember
                );

                if (result != null && result.size() >= 2) {
                    boolean allowed = result.get(0) == 1L;
                    long remaining = result.get(1);
                    return new RateLimitResult(allowed, limit, Math.max(0, remaining), 60);
                }
            } catch (Exception e) {
                log.warn("Redis rate limiter failed for IP: {}, failing over to local limiter: {}", clientIp, e.getMessage());
            }
        }

        // Local in-memory sliding window fallback
        return checkLocalFallback(clientIp, action, limit);
    }

    private RateLimitResult checkLocalFallback(String clientIp, String action, int limit) {
        long currentMinute = Instant.now().getEpochSecond() / 60;
        String bucketKey = action + ":" + clientIp + ":" + currentMinute;

        AtomicInteger counter = localFallbackCounts.computeIfAbsent(bucketKey, k -> new AtomicInteger(0));
        int count = counter.incrementAndGet();

        // Evict older minute buckets to prevent memory leak
        if (localFallbackCounts.size() > 5000) {
            localFallbackCounts.entrySet().removeIf(entry -> !entry.getKey().endsWith(":" + currentMinute));
        }

        boolean allowed = count <= limit;
        long remaining = Math.max(0, limit - count);
        long resetSeconds = 60 - (Instant.now().getEpochSecond() % 60);

        return new RateLimitResult(allowed, limit, remaining, resetSeconds);
    }

    public int getDefaultRequestsPerMinute() {
        return defaultRequestsPerMinute;
    }
}
