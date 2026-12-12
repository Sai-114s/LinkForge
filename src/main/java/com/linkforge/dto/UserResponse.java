package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * Safe user profile DTO without sensitive fields such as password hashes.
 */
@Schema(description = "Authenticated user profile")
public record UserResponse(
        @Schema(description = "User ID", example = "1")
        Long id,

        @Schema(description = "User display name", example = "John")
        String name,

        @Schema(description = "User email address", example = "john@example.com")
        String email,

        @Schema(description = "Account creation timestamp")
        LocalDateTime createdAt
) {
}
