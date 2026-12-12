package com.linkforge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Login request payload.
 */
@Schema(description = "User login request payload")
public record LoginRequest(
        @Schema(description = "Registered email address", example = "john@example.com")
        @NotBlank(message = "Email must not be blank")
        @Email(message = "Email must be a valid email address")
        String email,

        @Schema(description = "Account password", example = "StrongPassword123!")
        @NotBlank(message = "Password must not be blank")
        String password
) {
}
