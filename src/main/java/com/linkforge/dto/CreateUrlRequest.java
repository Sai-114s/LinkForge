package com.linkforge.dto;

import com.linkforge.util.UrlValidator;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Request payload for creating a shortened URL.
 */
@Schema(description = "Request body for shortening a long URL")
public record CreateUrlRequest(
        @Schema(
                description = "Target HTTP or HTTPS URL to shorten",
                example = "https://example.com/products/electronics"
        )
        @NotBlank(message = "Original URL must not be empty")
        @Size(
                max = UrlValidator.MAX_URL_LENGTH,
                message = "Original URL must not exceed " + UrlValidator.MAX_URL_LENGTH + " characters"
        )
        String originalUrl,

        @Schema(
                description = "Optional future expiration timestamp (ISO-8601)",
                nullable = true
        )
        @Future(message = "Expiration date must be in the future")
        LocalDateTime expiresAt
) {
    public CreateUrlRequest(String originalUrl) {
        this(originalUrl, null);
    }
}
