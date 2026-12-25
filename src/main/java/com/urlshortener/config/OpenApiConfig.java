package com.urlshortener.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI 3.0 / Swagger UI configuration defining API metadata,
 * licensing, and server target defaults for the URL shortener service.
 */
@Configuration
public class OpenApiConfig {

    /**
     * Builds the OpenAPI specification bean exposed via Swagger UI.
     *
     * @return Configured {@link OpenAPI} metadata descriptor
     */
    @Bean
    public OpenAPI urlShortenerOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("High-Performance URL Shortener API")
                        .description("Production-grade URL Shortener engine built with Spring Boot, PostgreSQL, and Redis caching. " +
                                "Engineered for 3,000+ req/s with sub-20ms p95 latency, distributed rate limiting, and real-time click analytics.")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Vansh Gour")
                                .url("https://github.com/vansh-gour"))
                        .license(new License().name("MIT").url("https://opensource.org/licenses/MIT")))
                .servers(List.of(
                        new Server().url("/").description("Current Server")
                ));
    }
}
