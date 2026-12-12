package com.linkforge.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized JWT signing and expiration configuration.
 */
@Validated
@ConfigurationProperties(prefix = "linkforge.jwt")
public record JwtProperties(
        @NotBlank String secret,
        @Positive long expirationMs
) {
}
