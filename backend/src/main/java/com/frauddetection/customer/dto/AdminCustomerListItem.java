package com.frauddetection.customer.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Admin customer list item matching DESIGN §10.5 D12.
 */
public record AdminCustomerListItem(
        UUID id,
        String name,
        String email,
        String registeredLocation,
        boolean enabled,
        Instant createdAt,
        long transactionCount,
        long alertCount
) {
}
