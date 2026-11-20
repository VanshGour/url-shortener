package com.urlshortener.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.urlshortener.dto.CreateShortUrlRequest;
import com.urlshortener.dto.ShortUrlResponse;
import com.urlshortener.dto.UrlAnalyticsResponse;
import com.urlshortener.exception.GlobalExceptionHandler;
import com.urlshortener.exception.UrlNotFoundException;
import com.urlshortener.model.ShortUrl;
import com.urlshortener.service.AnalyticsService;
import com.urlshortener.service.UrlShortenerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Url Controllers WebMvc Unit Tests")
class UrlShortenerControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private UrlShortenerService urlShortenerService;

    @Mock
    private AnalyticsService analyticsService;

    @InjectMocks
    private UrlShortenerController urlShortenerController;

    @InjectMocks
    private UrlRedirectController urlRedirectController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(urlShortenerController, urlRedirectController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/urls should return 201 Created with ShortUrlResponse")
    void testCreateShortUrlEndpoint() throws Exception {
        CreateShortUrlRequest request = new CreateShortUrlRequest("https://spring.io/projects/spring-boot");
        ShortUrlResponse mockResponse = new ShortUrlResponse(
                "abc1234",
                "http://localhost:8080/abc1234",
                "https://spring.io/projects/spring-boot",
                Instant.now(),
                null,
                0L,
                true,
                false
        );

        when(urlShortenerService.createShortUrl(any(CreateShortUrlRequest.class), anyString()))
                .thenReturn(mockResponse);

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").value("abc1234"))
                .andExpect(jsonPath("$.shortUrl").value("http://localhost:8080/abc1234"))
                .andExpect(jsonPath("$.originalUrl").value("https://spring.io/projects/spring-boot"));
    }

    @Test
    @DisplayName("GET /{shortCode} should return 302 Found redirect to original destination")
    void testRedirectEndpoint() throws Exception {
        String shortCode = "mySlug";
        String target = "https://redis.io/documentation";

        when(urlShortenerService.getOriginalUrl(eq(shortCode), eq(false))).thenReturn(target);

        mockMvc.perform(get("/" + shortCode))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", target));

        verify(analyticsService).recordClick(eq(shortCode), anyString(), any(), any());
    }

    @Test
    @DisplayName("GET /{shortCode} should return 404 Not Found when code does not exist")
    void testRedirectNotFound() throws Exception {
        String shortCode = "missing";
        when(urlShortenerService.getOriginalUrl(eq(shortCode), eq(false)))
                .thenThrow(new UrlNotFoundException(shortCode));

        mockMvc.perform(get("/" + shortCode))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Short URL not found: missing"));
    }

    @Test
    @DisplayName("GET /api/v1/urls/{shortCode}/analytics should return analytics report")
    void testGetAnalyticsEndpoint() throws Exception {
        String shortCode = "statCode";
        ShortUrl shortUrl = new ShortUrl(shortCode, "https://example.com", null, false);
        UrlAnalyticsResponse analytics = new UrlAnalyticsResponse(
                shortCode,
                "https://example.com",
                150L,
                42L,
                Map.of("Chrome", 100L, "Firefox", 50L),
                Map.of("Windows", 120L, "macOS", 30L),
                Map.of("Desktop", 130L, "Mobile", 20L),
                Map.of("Google", 80L),
                Map.of("US", 90L),
                Collections.emptyList()
        );

        when(urlShortenerService.getShortUrlEntity(shortCode)).thenReturn(shortUrl);
        when(analyticsService.getAnalytics(shortUrl)).thenReturn(analytics);

        mockMvc.perform(get("/api/v1/urls/" + shortCode + "/analytics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortCode").value(shortCode))
                .andExpect(jsonPath("$.totalClicks").value(150))
                .andExpect(jsonPath("$.last24HoursClicks").value(42));
    }
}
