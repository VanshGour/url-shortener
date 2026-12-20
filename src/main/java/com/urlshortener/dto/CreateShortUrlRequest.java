package com.urlshortener.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Request DTO for creating a short URL, supporting optional custom aliases,
 * relative TTL durations, and explicit expiration timestamps.
 */
public class CreateShortUrlRequest {

    @NotBlank(message = "Original URL cannot be blank")
    @Size(max = 2048, message = "URL length cannot exceed 2048 characters")
    private String originalUrl;

    @Pattern(regexp = "^[a-zA-Z0-9-_]{3,32}$", message = "Custom alias must be 3-32 alphanumeric characters, dashes, or underscores")
    private String customAlias;

    private Long ttlSeconds;

    private Instant expiresAt;

    public CreateShortUrlRequest() {
    }

    public CreateShortUrlRequest(String originalUrl) {
        this.originalUrl = originalUrl;
    }

    public CreateShortUrlRequest(String originalUrl, String customAlias, Long ttlSeconds, Instant expiresAt) {
        this.originalUrl = originalUrl;
        this.customAlias = customAlias;
        this.ttlSeconds = ttlSeconds;
        this.expiresAt = expiresAt;
    }

    public String getOriginalUrl() {
        return originalUrl;
    }

    public void setOriginalUrl(String originalUrl) {
        this.originalUrl = originalUrl;
    }

    public String getCustomAlias() {
        return customAlias;
    }

    public void setCustomAlias(String customAlias) {
        this.customAlias = customAlias;
    }

    public Long getTtlSeconds() {
        return ttlSeconds;
    }

    public void setTtlSeconds(Long ttlSeconds) {
        this.ttlSeconds = ttlSeconds;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }
}
