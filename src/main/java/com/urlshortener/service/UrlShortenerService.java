package com.urlshortener.service;

import com.urlshortener.dto.CreateShortUrlRequest;
import com.urlshortener.dto.LatencyBenchmarkResponse;
import com.urlshortener.dto.LatencyBenchmarkResponse.BenchmarkStats;
import com.urlshortener.dto.ShortUrlResponse;
import com.urlshortener.exception.AliasAlreadyExistsException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.UrlExpiredException;
import com.urlshortener.exception.UrlNotFoundException;
import com.urlshortener.model.ShortUrl;
import com.urlshortener.repository.ShortUrlRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Service managing high-throughput URL shortening, multi-tier Cache-Aside
 * Redis resolution, sentinel 404 caching, and Base62 mathematical encoding.
 */
@Service
public class UrlShortenerService {

    private static final Logger log = LoggerFactory.getLogger(UrlShortenerService.class);

    private static final String CACHE_KEY_PREFIX = "url:";
    private static final String CACHE_NULL_VALUE = "__404__";
    private static final Duration NULL_CACHE_TTL = Duration.ofMinutes(1);

    private final ShortUrlRepository shortUrlRepository;
    private final Base62Encoder base62Encoder;
    private final StringRedisTemplate redisTemplate;

    @Value("${app.cache.enabled:true}")
    private boolean cacheEnabled;

    @Value("${app.cache.default-ttl-hours:24}")
    private int defaultCacheTtlHours;

    @Value("${app.base-url:http://localhost:8080}")
    private String defaultBaseUrl;

    @Autowired
    public UrlShortenerService(ShortUrlRepository shortUrlRepository,
                               Base62Encoder base62Encoder,
                               @Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.shortUrlRepository = shortUrlRepository;
        this.base62Encoder = base62Encoder;
        this.redisTemplate = redisTemplate;
    }

    /**
     * Creates a new short URL.
     */
    @Transactional
    public ShortUrlResponse createShortUrl(CreateShortUrlRequest request, String baseUrl) {
        String originalUrl = validateAndNormalizeUrl(request.getOriginalUrl());

        // Calculate expiration if TTL seconds or explicit expiresAt provided
        Instant expiresAt = request.getExpiresAt();
        if (expiresAt == null && request.getTtlSeconds() != null && request.getTtlSeconds() > 0) {
            expiresAt = Instant.now().plusSeconds(request.getTtlSeconds());
        }

        ShortUrl shortUrl;
        if (request.getCustomAlias() != null && !request.getCustomAlias().isBlank()) {
            String alias = request.getCustomAlias().trim();
            if (shortUrlRepository.existsByShortCode(alias)) {
                throw new AliasAlreadyExistsException(alias);
            }
            shortUrl = new ShortUrl(alias, originalUrl, expiresAt, true);
            shortUrl = shortUrlRepository.save(shortUrl);
        } else {
            // High-throughput collision-free generation using DB sequence + Base62
            shortUrl = new ShortUrl("temp", originalUrl, expiresAt, false);
            shortUrl = shortUrlRepository.save(shortUrl);

            String generatedCode = base62Encoder.encode(shortUrl.getId());
            shortUrl.setShortCode(generatedCode);
            shortUrl = shortUrlRepository.save(shortUrl);
        }

        // Cache warm immediately (Write-Through)
        cacheUrl(shortUrl.getShortCode(), shortUrl.getOriginalUrl(), shortUrl.getExpiresAt());

        return mapToResponse(shortUrl, baseUrl);
    }

    /**
     * Resolves shortCode to original URL using Cache-Aside (Lazy Loading).
     *
     * @param shortCode    Short code or alias
     * @param bypassCache If true, bypasses Redis and queries DB directly (used for benchmarking)
     * @return Original URL
     */
    public String getOriginalUrl(String shortCode, boolean bypassCache) {
        // 1. Try Redis Cache (if caching is enabled and not bypassed)
        if (cacheEnabled && !bypassCache && redisTemplate != null) {
            try {
                String cachedUrl = redisTemplate.opsForValue().get(CACHE_KEY_PREFIX + shortCode);
                if (cachedUrl != null) {
                    if (CACHE_NULL_VALUE.equals(cachedUrl)) {
                        throw new UrlNotFoundException(shortCode);
                    }
                    return cachedUrl;
                }
            } catch (UrlNotFoundException e) {
                throw e;
            } catch (Exception e) {
                log.warn("Redis read error for key {}: {}, falling back to DB", shortCode, e.getMessage());
            }
        }

        // 2. Cache Miss or Bypassed: Query PostgreSQL
        ShortUrl shortUrl = shortUrlRepository.findByShortCodeAndIsActiveTrue(shortCode)
                .orElse(null);

        if (shortUrl == null) {
            // Anti-penetration: Cache the 404 for 60 seconds to protect DB from thundering herd DDoS
            if (cacheEnabled && !bypassCache && redisTemplate != null) {
                try {
                    redisTemplate.opsForValue().set(
                            CACHE_KEY_PREFIX + shortCode,
                            CACHE_NULL_VALUE,
                            NULL_CACHE_TTL.toSeconds(),
                            TimeUnit.SECONDS
                    );
                } catch (Exception ignored) {
                }
            }
            throw new UrlNotFoundException(shortCode);
        }

        // 3. Check Expiration
        if (shortUrl.isExpired()) {
            evictCache(shortCode);
            throw new UrlExpiredException(shortCode);
        }

        // 4. Cache the retrieved URL for subsequent requests
        if (cacheEnabled && !bypassCache) {
            cacheUrl(shortUrl.getShortCode(), shortUrl.getOriginalUrl(), shortUrl.getExpiresAt());
        }

        return shortUrl.getOriginalUrl();
    }

    /**
     * Gets short URL entity for metadata inspection.
     */
    @Transactional(readOnly = true)
    public ShortUrl getShortUrlEntity(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new UrlNotFoundException(shortCode));

        if (shortUrl.isExpired()) {
            throw new UrlExpiredException(shortCode);
        }
        return shortUrl;
    }

    /**
     * Deactivates a short URL and evicts it from the Redis cache.
     */
    @Transactional
    public void deactivateUrl(String shortCode) {
        shortUrlRepository.deactivate(shortCode);
        evictCache(shortCode);
    }

    /**
     * Lists recent URLs for dashboard.
     */
    @Transactional(readOnly = true)
    public List<ShortUrlResponse> getRecentUrls(String baseUrl) {
        return shortUrlRepository.findTop20ByOrderByCreatedAtDesc()
                .stream()
                .map(u -> mapToResponse(u, baseUrl))
                .toList();
    }

    /**
     * Executes side-by-side latency benchmark (direct Database hits vs Redis Cache hits).
     */
    @Transactional
    public LatencyBenchmarkResponse runLatencyBenchmark(int iterations) {
        int count = Math.min(Math.max(iterations, 50), 2000);

        // Create a dedicated benchmark short URL
        String benchCode = "bench-" + UUID.randomUUID().toString().substring(0, 8);
        ShortUrl shortUrl = new ShortUrl(benchCode, "https://example.com/benchmark-target", null, true);
        shortUrlRepository.save(shortUrl);

        // Pre-warm Redis for the cache test
        cacheUrl(benchCode, shortUrl.getOriginalUrl(), null);

        // 1. Measure direct Database lookups (Bypass cache)
        double[] dbLatencies = new double[count];
        for (int i = 0; i < count; i++) {
            long start = System.nanoTime();
            getOriginalUrl(benchCode, true);
            long elapsedNanos = System.nanoTime() - start;
            dbLatencies[i] = elapsedNanos / 1_000_000.0; // convert to ms
        }

        // 2. Measure Redis Cache lookups
        double[] cacheLatencies = new double[count];
        for (int i = 0; i < count; i++) {
            long start = System.nanoTime();
            getOriginalUrl(benchCode, false);
            long elapsedNanos = System.nanoTime() - start;
            cacheLatencies[i] = elapsedNanos / 1_000_000.0; // convert to ms
        }

        // Clean up benchmark URL
        shortUrlRepository.deactivate(benchCode);
        evictCache(benchCode);

        BenchmarkStats withoutCacheStats = calculateStats(dbLatencies);
        BenchmarkStats withCacheStats = calculateStats(cacheLatencies);

        double reductionPercent = ((withoutCacheStats.getP95LatencyMs() - withCacheStats.getP95LatencyMs())
                / withoutCacheStats.getP95LatencyMs()) * 100.0;
        double throughputFactor = withoutCacheStats.getP95LatencyMs() / Math.max(0.001, withCacheStats.getP95LatencyMs());

        return new LatencyBenchmarkResponse(
                count,
                withoutCacheStats,
                withCacheStats,
                Math.round(reductionPercent * 10.0) / 10.0,
                Math.round(throughputFactor * 10.0) / 10.0
        );
    }

    private BenchmarkStats calculateStats(double[] values) {
        Arrays.sort(values);
        double sum = 0;
        for (double v : values) sum += v;
        double mean = sum / values.length;

        double p50 = values[(int) (values.length * 0.50)];
        double p90 = values[(int) (values.length * 0.90)];
        double p95 = values[(int) (values.length * 0.95)];
        double p99 = values[(int) (values.length * 0.99)];
        double estimatedRps = mean > 0 ? (1000.0 / mean) : 10000;

        return new BenchmarkStats(
                round(mean),
                round(p50),
                round(p90),
                round(p95),
                round(p99),
                round(estimatedRps)
        );
    }

    private double round(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    private void cacheUrl(String shortCode, String originalUrl, Instant expiresAt) {
        if (!cacheEnabled || redisTemplate == null) return;
        try {
            long ttlSeconds = defaultCacheTtlHours * 3600L;
            if (expiresAt != null) {
                long secondsToExpiry = Duration.between(Instant.now(), expiresAt).getSeconds();
                if (secondsToExpiry <= 0) return;
                ttlSeconds = Math.min(ttlSeconds, secondsToExpiry);
            }
            redisTemplate.opsForValue().set(
                    CACHE_KEY_PREFIX + shortCode,
                    originalUrl,
                    ttlSeconds,
                    TimeUnit.SECONDS
            );
        } catch (Exception e) {
            log.warn("Failed to write key to Redis: {}", e.getMessage());
        }
    }

    private void evictCache(String shortCode) {
        if (redisTemplate == null) return;
        try {
            redisTemplate.delete(CACHE_KEY_PREFIX + shortCode);
            redisTemplate.delete("clicks:" + shortCode);
        } catch (Exception e) {
            log.warn("Failed to delete key from Redis: {}", e.getMessage());
        }
    }

    private String validateAndNormalizeUrl(String input) {
        if (input == null || input.isBlank()) {
            throw new InvalidUrlException("URL cannot be empty");
        }
        String trimmed = input.trim();

        // Reject dangerous or non-HTTP(S) schemes before normalizing bare domains
        int schemeIdx = trimmed.indexOf("://");
        if (schemeIdx > 0) {
            String scheme = trimmed.substring(0, schemeIdx).toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                throw new InvalidUrlException("Unsupported URL scheme: " + scheme);
            }
            trimmed = scheme + trimmed.substring(schemeIdx);
        } else if (trimmed.matches("(?i)^(javascript|data|vbscript|file|ftp):.*")) {
            throw new InvalidUrlException("Unsupported URL scheme");
        } else {
            trimmed = "https://" + trimmed;
        }

        try {
            URI uri = new URL(trimmed).toURI();
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                throw new InvalidUrlException("Invalid or missing hostname");
            }
            if (uri.getRawUserInfo() != null) {
                throw new InvalidUrlException("Embedded credentials in URLs are not permitted");
            }

            rejectPrivateOrLocalTarget(host);

            if (!host.contains(".")) {
                throw new InvalidUrlException("Invalid hostname: " + host);
            }
            return trimmed;
        } catch (MalformedURLException | URISyntaxException e) {
            throw new InvalidUrlException("Malformed URL structure: " + e.getMessage());
        }
    }

    /**
     * Blocks loopback, private, link-local (cloud metadata), and internal host targets to mitigate SSRF.
     */
    private void rejectPrivateOrLocalTarget(String host) {
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (normalizedHost.startsWith("[") && normalizedHost.endsWith("]")) {
            normalizedHost = normalizedHost.substring(1, normalizedHost.length() - 1);
        }

        if ("localhost".equals(normalizedHost)
                || normalizedHost.endsWith(".localhost")
                || normalizedHost.endsWith(".local")
                || normalizedHost.endsWith(".internal")) {
            throw new InvalidUrlException("Local or internal hostnames are not allowed: " + host);
        }

        try {
            InetAddress[] addresses = InetAddress.getAllByName(normalizedHost);
            for (InetAddress address : addresses) {
                if (isRestrictedIpAddress(address)) {
                    throw new InvalidUrlException("Private or loopback IP targets are not allowed: " + host);
                }
            }
        } catch (UnknownHostException ignored) {
            // Domain did not resolve in current environment; literal IPs are always resolved above
        }
    }

    private boolean isRestrictedIpAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }

        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            // CGNAT 100.64.0.0/10
            if (first == 100 && (second & 0xC0) == 64) {
                return true;
            }
        } else if (bytes.length == 16) {
            // Unique Local IPv6 fc00::/7
            if ((bytes[0] & 0xFE) == 0xFC) {
                return true;
            }
        }
        return false;
    }

    public ShortUrlResponse mapToResponse(ShortUrl shortUrl, String baseUrl) {
        String effectiveBaseUrl = (baseUrl != null && !baseUrl.isBlank()) ? baseUrl : defaultBaseUrl;
        if (effectiveBaseUrl.endsWith("/")) {
            effectiveBaseUrl = effectiveBaseUrl.substring(0, effectiveBaseUrl.length() - 1);
        }
        String fullShortUrl = effectiveBaseUrl + "/" + shortUrl.getShortCode();

        return new ShortUrlResponse(
                shortUrl.getShortCode(),
                fullShortUrl,
                shortUrl.getOriginalUrl(),
                shortUrl.getCreatedAt(),
                shortUrl.getExpiresAt(),
                shortUrl.getClickCount(),
                shortUrl.isActive(),
                shortUrl.isCustomAlias()
        );
    }
}
