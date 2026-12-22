package com.urlshortener.service;

import com.urlshortener.dto.CreateShortUrlRequest;
import com.urlshortener.dto.ShortUrlResponse;
import com.urlshortener.exception.AliasAlreadyExistsException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.UrlExpiredException;
import com.urlshortener.exception.UrlNotFoundException;
import com.urlshortener.model.ShortUrl;
import com.urlshortener.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("UrlShortenerService Unit & Caching Tests")
class UrlShortenerServiceTest {

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @Mock
    private Base62Encoder base62Encoder;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private UrlShortenerService urlShortenerService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(urlShortenerService, "cacheEnabled", true);
        ReflectionTestUtils.setField(urlShortenerService, "defaultCacheTtlHours", 24);
        ReflectionTestUtils.setField(urlShortenerService, "defaultBaseUrl", "http://localhost:8080");
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    @DisplayName("Should create short URL with generated Base62 code and warm Redis cache")
    void testCreateShortUrl_GeneratedCode() {
        CreateShortUrlRequest request = new CreateShortUrlRequest("https://google.com/search?q=spring");

        ShortUrl initialEntity = new ShortUrl("temp", "https://google.com/search?q=spring", null, false);
        initialEntity.setId(105L);

        when(shortUrlRepository.save(any(ShortUrl.class))).thenReturn(initialEntity);
        when(base62Encoder.encode(105L)).thenReturn("aB3k9X");

        ShortUrlResponse response = urlShortenerService.createShortUrl(request, "http://localhost:8080");

        assertNotNull(response);
        assertEquals("aB3k9X", response.getShortCode());
        assertEquals("http://localhost:8080/aB3k9X", response.getShortUrl());
        assertEquals("https://google.com/search?q=spring", response.getOriginalUrl());

        // Verify write-through cache warming in Redis
        verify(valueOperations).set(eq("url:aB3k9X"), eq("https://google.com/search?q=spring"), anyLong(), eq(TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Should create short URL with custom alias when available")
    void testCreateShortUrl_CustomAlias() {
        CreateShortUrlRequest request = new CreateShortUrlRequest("https://github.com", "my-repo", null, null);

        when(shortUrlRepository.existsByShortCode("my-repo")).thenReturn(false);
        ShortUrl saved = new ShortUrl("my-repo", "https://github.com", null, true);
        saved.setId(1L);
        when(shortUrlRepository.save(any(ShortUrl.class))).thenReturn(saved);

        ShortUrlResponse response = urlShortenerService.createShortUrl(request, "http://localhost:8080");

        assertEquals("my-repo", response.getShortCode());
        assertTrue(response.isCustomAlias());
        verify(valueOperations).set(eq("url:my-repo"), eq("https://github.com"), anyLong(), eq(TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Should throw AliasAlreadyExistsException if custom alias is taken")
    void testCreateShortUrl_DuplicateAlias() {
        CreateShortUrlRequest request = new CreateShortUrlRequest("https://github.com", "taken-alias", null, null);
        when(shortUrlRepository.existsByShortCode("taken-alias")).thenReturn(true);

        assertThrows(AliasAlreadyExistsException.class, () ->
                urlShortenerService.createShortUrl(request, "http://localhost:8080"));
        verify(shortUrlRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject invalid URL formats")
    void testCreateShortUrl_InvalidUrl() {
        CreateShortUrlRequest request = new CreateShortUrlRequest("not-a-valid-domain");

        assertThrows(InvalidUrlException.class, () ->
                urlShortenerService.createShortUrl(request, "http://localhost:8080"));
    }

    @Test
    @DisplayName("Cache-Aside Hit: Should return cached URL directly without querying PostgreSQL")
    void testGetOriginalUrl_CacheHit() {
        String shortCode = "cachedCode";
        String expectedUrl = "https://redis-cached.org/fast";

        when(valueOperations.get("url:" + shortCode)).thenReturn(expectedUrl);

        String result = urlShortenerService.getOriginalUrl(shortCode, false);

        assertEquals(expectedUrl, result);
        // Crucial verification: zero database interactions on cache hit!
        verify(shortUrlRepository, never()).findByShortCodeAndIsActiveTrue(anyString());
    }

    @Test
    @DisplayName("Cache-Aside Miss: Should query PostgreSQL and populate Redis cache")
    void testGetOriginalUrl_CacheMiss() {
        String shortCode = "missCode";
        String targetUrl = "https://db-queried.org/target";
        ShortUrl entity = new ShortUrl(shortCode, targetUrl, null, false);

        when(valueOperations.get("url:" + shortCode)).thenReturn(null); // Cache Miss
        when(shortUrlRepository.findByShortCodeAndIsActiveTrue(shortCode)).thenReturn(Optional.of(entity));

        String result = urlShortenerService.getOriginalUrl(shortCode, false);

        assertEquals(targetUrl, result);
        // Verifies database was queried and cache was populated
        verify(shortUrlRepository).findByShortCodeAndIsActiveTrue(shortCode);
        verify(valueOperations).set(eq("url:" + shortCode), eq(targetUrl), anyLong(), eq(TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Anti-Penetration Guard: Should cache sentinel value on 404 to protect DB")
    void testGetOriginalUrl_NotFoundAntiPenetration() {
        String shortCode = "nonExistent";

        when(valueOperations.get("url:" + shortCode)).thenReturn(null);
        when(shortUrlRepository.findByShortCodeAndIsActiveTrue(shortCode)).thenReturn(Optional.empty());

        assertThrows(UrlNotFoundException.class, () ->
                urlShortenerService.getOriginalUrl(shortCode, false));

        // Verifies sentinel __404__ is cached for 60 seconds
        verify(valueOperations).set(eq("url:" + shortCode), eq("__404__"), eq(60L), eq(TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Should throw UrlExpiredException if link past expiration timestamp")
    void testGetOriginalUrl_Expired() {
        String shortCode = "expiredCode";
        Instant past = Instant.now().minus(2, ChronoUnit.HOURS);
        ShortUrl entity = new ShortUrl(shortCode, "https://expired.org", past, false);

        when(valueOperations.get("url:" + shortCode)).thenReturn(null);
        when(shortUrlRepository.findByShortCodeAndIsActiveTrue(shortCode)).thenReturn(Optional.of(entity));

        assertThrows(UrlExpiredException.class, () ->
                urlShortenerService.getOriginalUrl(shortCode, false));

        // Verifies cache eviction on expiration
        verify(redisTemplate).delete("url:" + shortCode);
    }

    @Test
    @DisplayName("SSRF & Scheme Guard: Should reject localhost, private/metadata IPs, and non-HTTP schemes")
    void testCreateShortUrl_RejectsSsrfAndUnsafeSchemes() {
        String[] unsafeTargets = {
                "http://localhost:8080/actuator",
                "http://127.0.0.1:6379/",
                "http://169.254.169.254/latest/meta-data/",
                "http://10.0.0.5/internal",
                "http://192.168.1.1/admin",
                "http://[::1]:8080/",
                "javascript:alert(1)",
                "file:///etc/passwd",
                "ftp://example.com/archive.zip",
                "https://user:secret@example.com/path"
        };

        for (String target : unsafeTargets) {
            CreateShortUrlRequest request = new CreateShortUrlRequest(target);
            assertThrows(InvalidUrlException.class,
                    () -> urlShortenerService.createShortUrl(request, "http://localhost:8080"),
                    "Expected InvalidUrlException for unsafe URL: " + target);
        }

        verify(shortUrlRepository, never()).save(any());
    }
}
