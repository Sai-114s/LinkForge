package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/**
 * Aggregated click count for a single calendar date.
 */
@Schema(description = "Daily click count bucket")
public record DailyClickCount(
        @Schema(description = "Calendar date (YYYY-MM-DD)", example = "2026-12-10")
        LocalDate date,

        @Schema(description = "Number of successful redirects on this date", example = "120")
        long clicks
) {
}
