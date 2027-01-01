package com.urlshortener.service;

import com.urlshortener.dto.ClickDetailDto;
import com.urlshortener.dto.UrlAnalyticsResponse;
import com.urlshortener.model.ClickAnalytics;
import com.urlshortener.model.ShortUrl;
import com.urlshortener.repository.ClickAnalyticsRepository;
import com.urlshortener.repository.ShortUrlRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Service responsible for decoupled asynchronous click analytics,
 * atomic Redis click counters, and periodic scheduled batch synchronization to PostgreSQL.
 */
@Service
public class AnalyticsService {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsService.class);

    private final ClickAnalyticsRepository analyticsRepository;
    private final ShortUrlRepository shortUrlRepository;
    private final StringRedisTemplate redisTemplate;

    // Buffer to track pending DB increments when Redis is used
    private final ConcurrentHashMap<String, Long> pendingClickIncrements = new ConcurrentHashMap<>();

    /** Constructs {@link AnalyticsService} with analytics repositories and an optional Redis template. */
    @Autowired
    public AnalyticsService(ClickAnalyticsRepository analyticsRepository,
                            ShortUrlRepository shortUrlRepository,
                            @Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.analyticsRepository = analyticsRepository;
        this.shortUrlRepository = shortUrlRepository;
        this.redisTemplate = redisTemplate;
    }

    /**
     * Non-blocking asynchronous click recorder.
     * Runs in a background thread pool, completely decoupled from the redirect HTTP response.
     */
    @Async("analyticsExecutor")
    public void recordClick(String shortCode, String clientIp, String userAgent, String referer) {
        try {
            // 1. Fast Redis atomic counter increment
            if (redisTemplate != null) {
                try {
                    redisTemplate.opsForValue().increment("clicks:" + shortCode);
                } catch (Exception e) {
                    log.debug("Redis click counter error: {}", e.getMessage());
                }
            }
            pendingClickIncrements.merge(shortCode, 1L, Long::sum);

            // 2. Parse User-Agent & Device info
            String browser = parseBrowser(userAgent);
            String os = parseOperatingSystem(userAgent);
            String device = parseDeviceType(userAgent);
            String ipHash = hashIp(clientIp);
            String sanitizedReferer = (referer != null && !referer.isBlank()) ? referer : "Direct";

            // 3. Persist individual click analytics event to database
            ClickAnalytics analytics = new ClickAnalytics(
                    shortCode,
                    ipHash,
                    userAgent != null ? (userAgent.length() > 500 ? userAgent.substring(0, 500) : userAgent) : "Unknown",
                    sanitizedReferer,
                    browser,
                    os,
                    device,
                    "Unknown" // Can be enhanced with GeoIP if desired
            );
            analyticsRepository.save(analytics);
        } catch (Exception e) {
            log.error("Failed to record click analytics for shortCode {}: {}", shortCode, e.getMessage());
        }
    }

    /**
     * Flushes buffered click count deltas to the persistent PostgreSQL table every 5 seconds.
     */
    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void flushClickCountsToDatabase() {
        if (pendingClickIncrements.isEmpty()) {
            return;
        }

        Map<String, Long> toFlush = new HashMap<>(pendingClickIncrements);
        pendingClickIncrements.clear();

        for (Map.Entry<String, Long> entry : toFlush.entrySet()) {
            try {
                shortUrlRepository.incrementClickCount(entry.getKey(), entry.getValue());
            } catch (Exception e) {
                log.error("Failed to sync click count to DB for {}: {}", entry.getKey(), e.getMessage());
                // Re-queue on failure
                pendingClickIncrements.merge(entry.getKey(), entry.getValue(), Long::sum);
            }
        }
    }

    /**
     * Retrieves aggregated analytics report for a given short URL.
     */
    @Transactional(readOnly = true)
    public UrlAnalyticsResponse getAnalytics(ShortUrl shortUrl) {
        String shortCode = shortUrl.getShortCode();
        long totalClicks = shortUrl.getClickCount() + pendingClickIncrements.getOrDefault(shortCode, 0L);

        // Fetch real-time Redis counter if higher
        if (redisTemplate != null) {
            try {
                String redisClicks = redisTemplate.opsForValue().get("clicks:" + shortCode);
                if (redisClicks != null) {
                    long rc = Long.parseLong(redisClicks);
                    if (rc > totalClicks) {
                        totalClicks = rc;
                    }
                }
            } catch (Exception ignored) {
            }
        }

        Instant last24Hours = Instant.now().minus(24, ChronoUnit.HOURS);
        long last24hClicks = analyticsRepository.countByShortCodeAndClickedAtAfter(shortCode, last24Hours);

        Map<String, Long> browsers = toMap(analyticsRepository.countClicksByBrowser(shortCode));
        Map<String, Long> osMap = toMap(analyticsRepository.countClicksByOperatingSystem(shortCode));
        Map<String, Long> devices = toMap(analyticsRepository.countClicksByDeviceType(shortCode));
        Map<String, Long> referrers = toMap(analyticsRepository.countClicksByReferer(shortCode));
        Map<String, Long> countries = toMap(analyticsRepository.countClicksByCountry(shortCode));

        List<ClickDetailDto> recent = analyticsRepository.findTop50ByShortCodeOrderByClickedAtDesc(shortCode)
                .stream()
                .map(c -> new ClickDetailDto(
                        c.getClickedAt(),
                        c.getBrowser(),
                        c.getOperatingSystem(),
                        c.getDeviceType(),
                        c.getReferer(),
                        c.getCountry()))
                .collect(Collectors.toList());

        return new UrlAnalyticsResponse(
                shortCode,
                shortUrl.getOriginalUrl(),
                totalClicks,
                last24hClicks,
                browsers,
                osMap,
                devices,
                referrers,
                countries,
                recent
        );
    }

    private Map<String, Long> toMap(List<Object[]> rows) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row.length >= 2 && row[0] != null) {
                map.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
            }
        }
        return map;
    }

    private String hashIp(String ip) {
        if (ip == null || ip.isBlank()) return "unknown";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(ip.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) { // 16 hex chars
                sb.append(String.format("%02x", hash[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return "anon";
        }
    }

    private String parseBrowser(String ua) {
        if (ua == null) return "Unknown";
        String lower = ua.toLowerCase();
        if (lower.contains("edg/")) return "Edge";
        if (lower.contains("chrome") && !lower.contains("edg/")) return "Chrome";
        if (lower.contains("safari") && !lower.contains("chrome")) return "Safari";
        if (lower.contains("firefox")) return "Firefox";
        if (lower.contains("curl") || lower.contains("postman") || lower.contains("k6")) return "API Client";
        return "Other";
    }

    private String parseOperatingSystem(String ua) {
        if (ua == null) return "Unknown";
        String lower = ua.toLowerCase();
        if (lower.contains("windows")) return "Windows";
        if (lower.contains("macintosh") || lower.contains("mac os")) return "macOS";
        if (lower.contains("android")) return "Android";
        if (lower.contains("iphone") || lower.contains("ipad")) return "iOS";
        if (lower.contains("linux")) return "Linux";
        return "Other";
    }

    private String parseDeviceType(String ua) {
        if (ua == null) return "Unknown";
        String lower = ua.toLowerCase();
        if (lower.contains("mobile") || lower.contains("android") || lower.contains("iphone")) return "Mobile";
        if (lower.contains("tablet") || lower.contains("ipad")) return "Tablet";
        if (lower.contains("bot") || lower.contains("spider") || lower.contains("crawler")) return "Bot";
        return "Desktop";
    }
}
