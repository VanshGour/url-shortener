package com.urlshortener.controller;

import com.urlshortener.dto.CreateShortUrlRequest;
import com.urlshortener.dto.LatencyBenchmarkResponse;
import com.urlshortener.dto.ShortUrlResponse;
import com.urlshortener.dto.UrlAnalyticsResponse;
import com.urlshortener.model.ShortUrl;
import com.urlshortener.service.AnalyticsService;
import com.urlshortener.service.UrlShortenerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * REST controller exposing versioned URL management endpoints under {@code /api/v1/urls},
 * including link creation, metadata inspection, click analytics, deactivation, and cache benchmarks.
 */
@RestController
@RequestMapping("/api/v1/urls")
@Tag(name = "URL Shortener API", description = "Endpoints for link creation, metadata, analytics, and performance benchmarks")
public class UrlShortenerController {

    private final UrlShortenerService urlShortenerService;
    private final AnalyticsService analyticsService;

    @Autowired
    public UrlShortenerController(UrlShortenerService urlShortenerService, AnalyticsService analyticsService) {
        this.urlShortenerService = urlShortenerService;
        this.analyticsService = analyticsService;
    }

    /** Validates the request payload, generates or assigns a short slug, and returns HTTP 201 Created. */
    @PostMapping
    @Operation(summary = "Create short URL", description = "Generates a short URL using Base62 encoding or optional custom alias with configurable TTL")
    public ResponseEntity<ShortUrlResponse> createShortUrl(
            @Valid @RequestBody CreateShortUrlRequest request,
            HttpServletRequest servletRequest) {

        String baseUrl = ServletUriComponentsBuilder.fromRequestUri(servletRequest)
                .replacePath(null)
                .build()
                .toUriString();

        ShortUrlResponse response = urlShortenerService.createShortUrl(request, baseUrl);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{shortCode}")
    @Operation(summary = "Get short URL metadata", description = "Fetches short URL configuration, creation timestamp, expiration, and current status")
    public ResponseEntity<ShortUrlResponse> getShortUrlMetadata(
            @Parameter(description = "Short code") @PathVariable String shortCode,
            HttpServletRequest servletRequest) {

        String baseUrl = ServletUriComponentsBuilder.fromRequestUri(servletRequest)
                .replacePath(null)
                .build()
                .toUriString();

        ShortUrl shortUrl = urlShortenerService.getShortUrlEntity(shortCode);
        return ResponseEntity.ok(urlShortenerService.mapToResponse(shortUrl, baseUrl));
    }

    @GetMapping("/{shortCode}/analytics")
    @Operation(summary = "Get click analytics", description = "Returns deep click analytics including total clicks, 24h activity, top browsers, OS, and referrers")
    public ResponseEntity<UrlAnalyticsResponse> getAnalytics(
            @Parameter(description = "Short code") @PathVariable String shortCode) {

        ShortUrl shortUrl = urlShortenerService.getShortUrlEntity(shortCode);
        UrlAnalyticsResponse analytics = analyticsService.getAnalytics(shortUrl);
        return ResponseEntity.ok(analytics);
    }

    @DeleteMapping("/{shortCode}")
    @Operation(summary = "Deactivate short URL", description = "Disables the short link and removes it immediately from Redis cache")
    public ResponseEntity<Void> deactivateUrl(
            @Parameter(description = "Short code") @PathVariable String shortCode) {

        urlShortenerService.deactivateUrl(shortCode);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @Operation(summary = "List recent short URLs", description = "Fetches the 20 most recently created short links")
    public ResponseEntity<List<ShortUrlResponse>> getRecentUrls(HttpServletRequest servletRequest) {
        String baseUrl = ServletUriComponentsBuilder.fromRequestUri(servletRequest)
                .replacePath(null)
                .build()
                .toUriString();

        return ResponseEntity.ok(urlShortenerService.getRecentUrls(baseUrl));
    }

    @PostMapping("/benchmark")
    @Operation(summary = "Run latency benchmark", description = "Executes an internal load benchmark comparing PostgreSQL query latency vs Redis cache hit latency")
    public ResponseEntity<LatencyBenchmarkResponse> runBenchmark(
            @RequestParam(defaultValue = "200") int iterations) {

        LatencyBenchmarkResponse benchmark = urlShortenerService.runLatencyBenchmark(iterations);
        return ResponseEntity.ok(benchmark);
    }
}
