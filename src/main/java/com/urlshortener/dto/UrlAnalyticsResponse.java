package com.urlshortener.dto;

import java.util.List;
import java.util.Map;

/**
 * Response DTO aggregating click statistics for a short URL,
 * including 24-hour counts, browser/OS/device/country breakdowns, and recent click events.
 */
public class UrlAnalyticsResponse {

    private String shortCode;
    private String originalUrl;
    private long totalClicks;
    private long last24HoursClicks;
    private Map<String, Long> topBrowsers;
    private Map<String, Long> topOperatingSystems;
    private Map<String, Long> topDevices;
    private Map<String, Long> topReferrers;
    private Map<String, Long> topCountries;
    private List<ClickDetailDto> recentClicks;

    public UrlAnalyticsResponse() {
    }

    public UrlAnalyticsResponse(String shortCode, String originalUrl, long totalClicks, long last24HoursClicks,
                                Map<String, Long> topBrowsers, Map<String, Long> topOperatingSystems,
                                Map<String, Long> topDevices, Map<String, Long> topReferrers,
                                Map<String, Long> topCountries, List<ClickDetailDto> recentClicks) {
        this.shortCode = shortCode;
        this.originalUrl = originalUrl;
        this.totalClicks = totalClicks;
        this.last24HoursClicks = last24HoursClicks;
        this.topBrowsers = topBrowsers;
        this.topOperatingSystems = topOperatingSystems;
        this.topDevices = topDevices;
        this.topReferrers = topReferrers;
        this.topCountries = topCountries;
        this.recentClicks = recentClicks;
    }

    public String getShortCode() {
        return shortCode;
    }

    public void setShortCode(String shortCode) {
        this.shortCode = shortCode;
    }

    public String getOriginalUrl() {
        return originalUrl;
    }

    public void setOriginalUrl(String originalUrl) {
        this.originalUrl = originalUrl;
    }

    public long getTotalClicks() {
        return totalClicks;
    }

    public void setTotalClicks(long totalClicks) {
        this.totalClicks = totalClicks;
    }

    public long getLast24HoursClicks() {
        return last24HoursClicks;
    }

    public void setLast24HoursClicks(long last24HoursClicks) {
        this.last24HoursClicks = last24HoursClicks;
    }

    public Map<String, Long> getTopBrowsers() {
        return topBrowsers;
    }

    public void setTopBrowsers(Map<String, Long> topBrowsers) {
        this.topBrowsers = topBrowsers;
    }

    public Map<String, Long> getTopOperatingSystems() {
        return topOperatingSystems;
    }

    public void setTopOperatingSystems(Map<String, Long> topOperatingSystems) {
        this.topOperatingSystems = topOperatingSystems;
    }

    public Map<String, Long> getTopDevices() {
        return topDevices;
    }

    public void setTopDevices(Map<String, Long> topDevices) {
        this.topDevices = topDevices;
    }

    public Map<String, Long> getTopReferrers() {
        return topReferrers;
    }

    public void setTopReferrers(Map<String, Long> topReferrers) {
        this.topReferrers = topReferrers;
    }

    public Map<String, Long> getTopCountries() {
        return topCountries;
    }

    public void setTopCountries(Map<String, Long> topCountries) {
        this.topCountries = topCountries;
    }

    public List<ClickDetailDto> getRecentClicks() {
        return recentClicks;
    }

    public void setRecentClicks(List<ClickDetailDto> recentClicks) {
        this.recentClicks = recentClicks;
    }
}
