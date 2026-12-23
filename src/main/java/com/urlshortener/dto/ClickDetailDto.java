package com.urlshortener.dto;

import java.time.Instant;

/** Data transfer object representing an individual click analytics event. */
public class ClickDetailDto {

    private Instant clickedAt;
    private String browser;
    private String operatingSystem;
    private String deviceType;
    private String referer;
    private String country;

    public ClickDetailDto() {
    }

    public ClickDetailDto(Instant clickedAt, String browser, String operatingSystem,
                          String deviceType, String referer, String country) {
        this.clickedAt = clickedAt;
        this.browser = browser;
        this.operatingSystem = operatingSystem;
        this.deviceType = deviceType;
        this.referer = referer;
        this.country = country;
    }

    public Instant getClickedAt() {
        return clickedAt;
    }

    public void setClickedAt(Instant clickedAt) {
        this.clickedAt = clickedAt;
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

    public String getReferer() {
        return referer;
    }

    public void setReferer(String referer) {
        this.referer = referer;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }
}
