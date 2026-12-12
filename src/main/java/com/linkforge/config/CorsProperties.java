package com.linkforge.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Externalized CORS configuration for frontend origins.
 */
@ConfigurationProperties(prefix = "linkforge.cors")
public record CorsProperties(
        List<String> allowedOrigins
) {
}
