package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Authentication response containing a short-lived JWT access token and user profile.
 */
@Schema(description = "Authentication response with JWT bearer token")
public record AuthResponse(
        @Schema(description = "Signed JWT access token")
        String accessToken,

        @Schema(description = "Token type", example = "Bearer")
        String tokenType,

        @Schema(description = "Token lifetime in seconds", example = "900")
        long expiresInSeconds,

        @Schema(description = "Authenticated user details")
        UserResponse user
) {
}
