package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;

import java.time.LocalDateTime;

/**
 * Partial update payload for modifying a short URL's active status or expiration timestamp.
 */
@Schema(description = "Request payload for updating a short URL's active status or expiration date")
public record UpdateUrlRequest(
        @Schema(description = "Activate or deactivate the short URL", example = "false", nullable = true)
        Boolean active,

        @Schema(description = "New future expiration timestamp (ISO-8601)", nullable = true)
        @Future(message = "Expiration date must be in the future")
        LocalDateTime expiresAt,

        @Schema(description = "Set true to remove the expiration timestamp", example = "false", nullable = true)
        Boolean clearExpiration
) {
    public UpdateUrlRequest(Boolean active, LocalDateTime expiresAt) {
        this(active, expiresAt, false);
    }
}
