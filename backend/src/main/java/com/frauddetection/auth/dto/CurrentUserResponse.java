package com.frauddetection.auth.dto;

import java.util.UUID;

/**
 * Current-user payload for {@code GET /api/v1/auth/me}.
 * {@code customerId} is serialized as {@code null} for administrators.
 */
public record CurrentUserResponse(
        UUID id,
        String name,
        String email,
        String role,
        UUID customerId
) {
}
