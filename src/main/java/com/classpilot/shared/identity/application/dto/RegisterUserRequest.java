package com.classpilot.shared.identity.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
        @NotBlank
        @Size(min = 3, max = 80)
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "Username may contain letters, numbers, dots, underscores, and hyphens")
        String username,
        @NotBlank
        @Email
        @Size(max = 254)
        String email,
        @NotBlank
        @Size(min = 2, max = 150)
        String displayName,
        @NotBlank
        @Size(min = 8, max = 72)
        String password) {
}
