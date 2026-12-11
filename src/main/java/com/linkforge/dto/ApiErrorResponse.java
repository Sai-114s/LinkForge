package com.linkforge.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Standard structured error payload returned by the global exception handler.
 */
public record ApiErrorResponse(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> validationErrors
) {
    public ApiErrorResponse(LocalDateTime timestamp, int status, String error, String message, String path) {
        this(timestamp, status, error, message, path, Map.of());
    }
}
