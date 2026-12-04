package com.frauddetection.customer.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Customer profile payload for {@code GET /api/v1/customer/profile}.
 */
public record CustomerProfileResponse(
        UUID customerId,
        String name,
        String email,
        String registeredLocation,
        Instant memberSince
) {
}
