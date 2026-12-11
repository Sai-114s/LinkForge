package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * Response payload returned after creating a shortened URL.
 */
@Schema(description = "Response containing the generated short URL and metadata")
public record CreateUrlResponse(
        @Schema(description = "Generated Base62 short code", example = "aB92xK")
        String shortCode,

        @Schema(description = "Full shortened URL", example = "https://linkforge.example/aB92xK")
        String shortUrl,

        @Schema(description = "Original target URL", example = "https://example.com/products/electronics")
        String originalUrl,

        @Schema(description = "Timestamp when the short URL was created")
        LocalDateTime createdAt,

        @Schema(description = "Optional expiration timestamp, or null if non-expiring", nullable = true)
        LocalDateTime expiresAt
) {
}
