package com.urlshortener.controller;

import com.urlshortener.service.AnalyticsService;
import com.urlshortener.service.UrlShortenerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URI;

/**
 * Controller handling low-latency HTTP 302 redirections for shortened slugs
 * and firing asynchronous click analytics without blocking the redirect path.
 */
@Controller
@Tag(name = "Redirection", description = "High-throughput short URL resolution and redirect engine")
public class UrlRedirectController {

    private final UrlShortenerService urlShortenerService;
    private final AnalyticsService analyticsService;

    @Autowired
    public UrlRedirectController(UrlShortenerService urlShortenerService, AnalyticsService analyticsService) {
        this.urlShortenerService = urlShortenerService;
        this.analyticsService = analyticsService;
    }

    /** Resolves a short code via cache-aside lookup and returns an HTTP 302 redirect while recording clicks asynchronously. */
    @GetMapping("/{shortCode:[a-zA-Z0-9-_]{3,32}}")
    @Operation(summary = "Redirect to original URL", description = "High-speed 302 redirection with Redis cache-aside lookup and async analytics tracking")
    public ResponseEntity<Void> redirect(
            @Parameter(description = "Short URL code or custom alias") @PathVariable String shortCode,
            @RequestParam(value = "preview", defaultValue = "false") boolean preview,
            HttpServletRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            @RequestHeader(value = HttpHeaders.REFERER, required = false) String referer) {

        String originalUrl = urlShortenerService.getOriginalUrl(shortCode, false);

        // Record click analytics asynchronously (zero latency impact on redirect)
        String clientIp = extractClientIp(request);
        analyticsService.recordClick(shortCode, clientIp, userAgent, referer);

        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(URI.create(originalUrl));
        headers.set(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, max-age=0, must-revalidate");

        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }

    private String extractClientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            return xf.split(",")[0].trim();
        }
        String xr = request.getHeader("X-Real-IP");
        if (xr != null && !xr.isBlank()) {
            return xr.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "127.0.0.1";
    }
}
