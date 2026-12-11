package com.linkforge.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Externalized application properties for LinkForge.
 */
@Validated
@ConfigurationProperties(prefix = "linkforge")
public record LinkForgeProperties(
        @NotBlank String baseUrl,
        @Min(4) @Max(16) int shortCodeLength,
        @Positive long defaultTtlHours,
        Duration cacheTtl,
        boolean cacheEnabled
) {
    @ConstructorBinding
    public LinkForgeProperties {
    }

    public LinkForgeProperties(
            String baseUrl,
            int shortCodeLength,
            long defaultTtlHours,
            Duration cacheTtl
    ) {
        this(baseUrl, shortCodeLength, defaultTtlHours, cacheTtl, true);
    }
}
