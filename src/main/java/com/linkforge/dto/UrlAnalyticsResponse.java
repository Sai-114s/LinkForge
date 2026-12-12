package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Analytics summary response DTO for a shortened URL.
 */
@Schema(description = "Click analytics summary for a shortened URL")
public record UrlAnalyticsResponse(
        @Schema(description = "Short code identifier", example = "aB92xK")
        String shortCode,

        @Schema(description = "Full shortened URL", example = "https://linkforge.example/aB92xK")
        String shortUrl,

        @Schema(description = "Original target URL", example = "https://example.com/products/electronics")
        String originalUrl,

        @Schema(description = "Total number of successful redirects", example = "42")
        Long totalClicks,

        @Schema(description = "Timestamp when the short URL was created")
        LocalDateTime createdAt,

        @Schema(description = "Timestamp of the most recent successful redirect, or null if never clicked", nullable = true)
        LocalDateTime lastClickedAt,

        @Schema(description = "Daily click counts ordered chronologically")
        List<DailyClickCount> dailyClicks
) {
}
