package com.linkforge.config;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Externalized rate-limiting configuration for authentication and URL creation endpoints.
 */
@Validated
@ConfigurationProperties(prefix = "linkforge.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        @Positive long registerCapacity,
        Duration registerWindow,
        @Positive long loginCapacity,
        Duration loginWindow,
        @Positive long urlCreateCapacity,
        Duration urlCreateWindow
) {
}
