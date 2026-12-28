package com.urlshortener.interceptor;

import com.urlshortener.exception.RateLimitExceededException;
import com.urlshortener.service.RateLimiterService;
import com.urlshortener.service.RateLimiterService.RateLimitResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * HTTP request interceptor enforcing per-IP sliding-window rate limits
 * across link creation, redirection, and read endpoints with RFC response headers.
 */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RateLimiterService rateLimiterService;

    @Autowired
    public RateLimitInterceptor(RateLimiterService rateLimiterService) {
        this.rateLimiterService = rateLimiterService;
    }

    /** Validates per-IP rate limits before controller dispatch and attaches RFC rate-limit headers. */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String uri = request.getRequestURI();
        String method = request.getMethod();

        // Skip static resources, swagger, actuator
        if (uri.startsWith("/swagger") || uri.startsWith("/v3/api-docs") ||
                uri.startsWith("/actuator") || uri.startsWith("/static") ||
                uri.endsWith(".css") || uri.endsWith(".js") || uri.endsWith(".ico") ||
                uri.equals("/") || uri.equals("/index.html")) {
            return true;
        }

        String clientIp = extractClientIp(request);
        String action = "read";
        int limit = rateLimiterService.getDefaultRequestsPerMinute();

        if (uri.startsWith("/api/v1/urls") && "POST".equalsIgnoreCase(method)) {
            action = "create";
            limit = 20; // 20 URL creations per minute per IP
        } else if (!uri.startsWith("/api/")) {
            action = "redirect";
            limit = 300; // 300 redirects per minute per IP
        }

        RateLimitResult result = rateLimiterService.checkRateLimit(clientIp, action, limit);

        // Attach standard rate limit headers
        response.setHeader("X-RateLimit-Limit", String.valueOf(result.getLimit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(result.getRemaining()));
        response.setHeader("X-RateLimit-Reset", String.valueOf(result.getResetSeconds()));

        if (!result.isAllowed()) {
            throw new RateLimitExceededException(
                    "Rate limit exceeded. Maximum " + result.getLimit() + " requests per minute allowed.",
                    result.getResetSeconds()
            );
        }

        return true;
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
