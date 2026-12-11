package com.linkforge.dto;

import java.time.LocalDateTime;

/**
 * Compact cache payload stored in Redis under {@code linkforge:url:{shortCode}}.
 */
public record CachedUrl(
        String originalUrl,
        LocalDateTime expiresAt
) {
}
