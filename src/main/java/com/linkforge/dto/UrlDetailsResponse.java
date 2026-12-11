package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * Detailed metadata response for an existing shortened URL.
 */
@Schema(description = "Detailed metadata and click count for a shortened URL")
public record UrlDetailsResponse(
        @Schema(description = "Short code identifier", example = "aB92xK")
        String shortCode,

        @Schema(description = "Full shortened URL", example = "https://linkforge.example/aB92xK")
        String shortUrl,

        @Schema(description = "Original target URL", example = "https://example.com/products/electronics")
        String originalUrl,

        @Schema(description = "Timestamp when the short URL was created")
        LocalDateTime createdAt,

        @Schema(description = "Expiration timestamp, or null if non-expiring", nullable = true)
        LocalDateTime expiresAt,

        @Schema(description = "Total number of successful redirects", example = "42")
        Long clickCount,

        @Schema(description = "Whether the short URL is currently active", example = "true")
        Boolean active
) {
}
