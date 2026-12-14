package com.urlshortener.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;

/**
 * JPA entity storing anonymized click analytics events in {@code click_analytics},
 * indexed by {@code shortCode} and {@code clickedAt} for time-window aggregations.
 */
@Entity
@Table(name = "click_analytics", indexes = {
    @Index(name = "idx_analytics_short_code", columnList = "shortCode"),
    @Index(name = "idx_analytics_clicked_at", columnList = "clickedAt")
})
public class ClickAnalytics implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String shortCode;

    @Column(nullable = false)
    private Instant clickedAt;

    @Column(length = 64)
    private String ipHash;

    @Column(columnDefinition = "TEXT")
    private String userAgent;

    @Column(length = 512)
    private String referer;

    @Column(length = 64)
    private String browser;

    @Column(length = 64)
    private String operatingSystem;

    @Column(length = 32)
    private String deviceType;

    @Column(length = 64)
    private String country;

    public ClickAnalytics() {
        this.clickedAt = Instant.now();
    }

    public ClickAnalytics(String shortCode, String ipHash, String userAgent, String referer,
                          String browser, String operatingSystem, String deviceType, String country) {
        this.shortCode = shortCode;
        this.clickedAt = Instant.now();
        this.ipHash = ipHash;
        this.userAgent = userAgent;
        this.referer = referer;
        this.browser = browser;
        this.operatingSystem = operatingSystem;
        this.deviceType = deviceType;
        this.country = country;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getShortCode() {
        return shortCode;
    }

    public void setShortCode(String shortCode) {
        this.shortCode = shortCode;
    }

    public Instant getClickedAt() {
        return clickedAt;
    }

    public void setClickedAt(Instant clickedAt) {
        this.clickedAt = clickedAt;
    }

    public String getIpHash() {
        return ipHash;
    }

    public void setIpHash(String ipHash) {
        this.ipHash = ipHash;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public String getReferer() {
        return referer;
    }

    public void setReferer(String referer) {
        this.referer = referer;
    }

    public String getBrowser() {
        return browser;
    }

    public void setBrowser(String browser) {
        this.browser = browser;
    }

    public String getOperatingSystem() {
        return operatingSystem;
    }

    public void setOperatingSystem(String operatingSystem) {
        this.operatingSystem = operatingSystem;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public void setDeviceType(String deviceType) {
        this.deviceType = deviceType;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }
}
