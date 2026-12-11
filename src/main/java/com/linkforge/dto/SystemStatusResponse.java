package com.linkforge.dto;

import java.time.LocalDateTime;

/**
 * Foundational API status response DTO.
 */
public record SystemStatusResponse(
        String application,
        String status,
        String baseUrl,
        LocalDateTime timestamp
) {
}
