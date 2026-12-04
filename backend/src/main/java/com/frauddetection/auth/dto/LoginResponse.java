package com.frauddetection.auth.dto;

import java.util.UUID;

/**
 * Login response payload for {@code POST /api/v1/auth/login}.
 */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserSummary user
) {
    /**
     * Authenticated user summary embedded in {@link LoginResponse}.
     */
    public record UserSummary(UUID id, String name, String email, String role) {
    }
}
